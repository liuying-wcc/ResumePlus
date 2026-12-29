package com.wcc.server.service.impl;

import com.wcc.common.context.UserContext;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.LoginDTO;
import com.wcc.pojo.dto.PasswordChangeDTO;
import com.wcc.pojo.dto.RefreshTokenDTO;
import com.wcc.pojo.entity.SysUser;
import com.wcc.pojo.vo.CaptchaVO;
import com.wcc.pojo.vo.LoginVO;
import com.wcc.pojo.vo.TokenVO;
import com.wcc.pojo.vo.UserProfileVO;
import com.wcc.server.config.properties.ResumePlusProperties;
import com.wcc.server.mapper.SysUserMapper;
import com.wcc.server.security.CaptchaImageRenderer;
import com.wcc.server.security.JwtUtils;
import com.wcc.server.security.LoginUser;
import com.wcc.server.security.RefreshTokenSessionService;
import com.wcc.server.security.TokenBlacklistService;
import com.wcc.server.service.SysUserService;
import com.wcc.server.utils.RedisKeys;
import com.wcc.server.utils.RedisPolicy;
import com.wcc.server.utils.RedisUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class SysUserServiceImpl implements SysUserService {

    private final CaptchaImageRenderer captchaRenderer;
    private final RedisUtils redis;
    private final AuthenticationManager authenticationManager;
    private final JwtUtils jwtUtils;
    private final TokenBlacklistService tokenBlacklistService;
    private final RefreshTokenSessionService refreshTokenSessions;
    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final ResumePlusProperties resumePlusProperties;

    private static final DefaultRedisScript<Long> CONSUME_CAPTCHA = RedisUtils.script("consume_captcha.lua", Long.class);
    private static final DefaultRedisScript<Long> REPLACE_CAPTCHA = RedisUtils.script("replace_captcha.lua", Long.class);
    private static final Set<String> ALLOWED_AVATAR_EXT = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp");

    @Override
    public CaptchaVO generateCaptcha(String oldCaptchaKey) {
        if (oldCaptchaKey != null && !oldCaptchaKey.matches("[0-9a-f]{32}")) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "旧验证码 key 格式错误");
        }
        CaptchaImageRenderer.CaptchaResult rendered = captchaRenderer.render();
        String captchaKey = UUID.randomUUID().toString().replace("-", "");
        List<String> keys = oldCaptchaKey == null
                ? List.of(RedisKeys.captcha(captchaKey))
                : List.of(RedisKeys.captcha(captchaKey), RedisKeys.captcha(oldCaptchaKey));
        Long result = redis.executeText(REPLACE_CAPTCHA, keys, rendered.code(),
                Long.toString(RedisPolicy.CAPTCHA_TTL.toMillis()));
        if (!Long.valueOf(1).equals(result)) {
            throw new IllegalStateException("Redis 未返回验证码替换结果");
        }
        return CaptchaVO.builder()
                .captchaKey(captchaKey)
                .captchaImage(rendered.dataUri())
                .build();
    }

    @Override
    public LoginVO login(LoginDTO dto) {
        validateCaptcha(dto.getCaptchaKey(), dto.getCaptchaCode());

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(dto.getUsername(), dto.getPassword())
            );
        } catch (BadCredentialsException e) {
            throw new BaseException(ErrorCode.INVALID_CREDENTIALS, "用户名或密码错误");
        }

        LoginUser loginUser = (LoginUser) authentication.getPrincipal();
        Long userId = loginUser.getUserId();

        String roleName = "OWNER";
        TokenVO tokens = issueTokenPair(userId, roleName);

        log.info("登录成功: userId={}, role={}", userId, roleName);
        return LoginVO.builder()
                .token(tokens.getToken())
                .refreshToken(tokens.getRefreshToken())
                .userId(userId)
                .userName(loginUser.getUsername())
                .avatar(loginUser.getAvatar())
                .build();
    }

    @Override
    public void changePassword(PasswordChangeDTO dto, String rawToken) {
        if (dto.getNewPassword() == null || dto.getNewPassword().length() < 8
                || dto.getNewPassword().getBytes(StandardCharsets.UTF_8).length > 72
                || !dto.getNewPassword().equals(dto.getConfirmPassword())) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "新密码至少 8 位且不超过 72 字节，两次输入必须一致");
        }

        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BaseException(ErrorCode.UNAUTHENTICATED, "未登录");
        }

        SysUser sysUser = sysUserMapper.selectById(userId);
        if (sysUser == null) {
            throw new BaseException(ErrorCode.USER_NOT_FOUND, "用户不存在");
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), sysUser.getPassWord())) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "旧密码不正确");
        }

        sysUser.setPassWord(passwordEncoder.encode(dto.getNewPassword()));
        sysUser.setUpdateTime(LocalDateTime.now());
        sysUserMapper.updateById(sysUser);

        // 将当前 JWT 加入 Redis 黑名单 + 踢掉该用户所有设备的会话，强制全部重新登录
        tokenBlacklistService.revoke(rawToken);
        revokeAllSessions(userId);
        log.info("密码修改成功: userId={}", userId);
    }

    @Override
    public TokenVO refresh(RefreshTokenDTO dto) {
        String rawToken = dto.getRefreshToken();
        if (rawToken == null || !jwtUtils.validateToken(rawToken)) {
            throw new BaseException(ErrorCode.UNAUTHENTICATED, "登录已过期，请重新登录");
        }
        // 拒绝 Access Token 充当 Refresh Token
        if (!jwtUtils.isRefreshToken(rawToken)) {
            throw new BaseException(ErrorCode.UNAUTHENTICATED, "非法的 Refresh Token");
        }

        Long userId = jwtUtils.getUserIdFromToken(rawToken);
        String oldRefreshTokenId = jwtUtils.getTokenId(rawToken);

        // 刷新前重查唯一有效所有者，拒绝旧角色令牌。
        SysUser sysUser = sysUserMapper.selectById(userId);
        if (sysUser == null || !sysUser.isLocalOwner() || !"OWNER".equals(jwtUtils.getRoleFromToken(rawToken))) {
            throw new BaseException(ErrorCode.UNAUTHENTICATED, "账号不可用，请重新登录");
        }

        String roleName = "OWNER";
        TokenVO tokens = refreshTokenSessions.rotate(userId, oldRefreshTokenId, roleName);
        log.info("Token 刷新成功: userId={}", userId);
        return tokens;
    }

    @Override
    public void logout(String accessToken, String refreshToken) {
        // 1. 拉黑当前 Access Token（剩余有效期内立即失效）
        tokenBlacklistService.revoke(accessToken);

        // 2. 删除当前设备的 Refresh Token 会话（幂等：token 无效时静默跳过）
        if (refreshToken != null && jwtUtils.validateToken(refreshToken) && jwtUtils.isRefreshToken(refreshToken)) {
            try {
                Long userId = jwtUtils.getUserIdFromToken(refreshToken);
                String refreshTokenId = jwtUtils.getTokenId(refreshToken);
                String rotatedAccessToken = refreshTokenSessions.revoke(userId, refreshTokenId);
                tokenBlacklistService.revoke(rotatedAccessToken);
                log.info("登出成功，Refresh Token 会话已删除: userId={}, refreshTokenId={}", userId, refreshTokenId);
            } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) {
                log.warn("登出清理 Refresh Token 失败: {}", e.getMessage());
            }
        }
    }

    private TokenVO issueTokenPair(Long userId, String role) {
        return refreshTokenSessions.create(userId, role);
    }

    private void revokeAllSessions(Long userId) {
        refreshTokenSessions.revokeAll(userId);
        log.info("已踢掉用户所有会话: userId={}", userId);
    }

    @Override
    public UserProfileVO getProfile(Long userId) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BaseException(ErrorCode.USER_NOT_FOUND, "用户不存在");
        }
        return UserProfileVO.builder()
                .userId(user.getId())
                .userName(user.getUserName())
                .avatar(user.getAvatar())
                .build();
    }

    @Override
    public String uploadAvatar(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请选择图片文件");
        }
        String original = file.getOriginalFilename();
        String ext = "";
        if (original != null && original.contains(".")) {
            ext = original.substring(original.lastIndexOf('.')).toLowerCase();
        }
        if (!ALLOWED_AVATAR_EXT.contains(ext)) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "仅支持 jpg/png/gif/webp 图片");
        }
        try {
            Path dir = Paths.get(resumePlusProperties.getUploadDir(), "avatar");
            Files.createDirectories(dir);
            // 文件名带时间戳，重新上传不覆盖旧文件、可绕过缓存
            String filename = userId + "_" + System.currentTimeMillis() + ext;
            file.transferTo(dir.resolve(filename).toAbsolutePath());
            String url = "/uploads/avatar/" + filename;

            SysUser user = sysUserMapper.selectById(userId);
            if (user != null) {
                user.setAvatar(url);
                user.setUpdateTime(LocalDateTime.now());
                sysUserMapper.updateById(user);
            }
            log.info("头像上传成功: userId={}, url={}", userId, url);
            return url;
        } catch (IOException e) {
            log.error("头像上传失败: userId={}", userId, e);
            throw new BaseException(ErrorCode.SYSTEM_ERROR, "头像上传失败，请重试");
        }
    }

    private void validateCaptcha(String captchaKey, String captchaCode) {
        if (!StringUtils.hasText(captchaKey) || !StringUtils.hasText(captchaCode)) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "验证码参数不能为空");
        }
        Long result = redis.executeText(CONSUME_CAPTCHA, List.of(RedisKeys.captcha(captchaKey)), captchaCode);
        if (result == null) {
            throw new IllegalStateException("Redis 未返回验证码校验结果");
        }
        if (result == 0) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "验证码已过期，请重新获取");
        }
        if (result != 1) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "验证码错误");
        }
    }
}
