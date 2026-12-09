package com.wcc.server.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.google.code.kaptcha.Producer;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.LoginDTO;
import com.wcc.pojo.dto.PasswordChangeDTO;
import com.wcc.pojo.dto.RefreshTokenDTO;
import com.wcc.pojo.dto.RegisterDTO;
import com.wcc.pojo.dto.UserProfileUpdateDTO;
import com.wcc.pojo.entity.SysAdmin;
import com.wcc.pojo.entity.SysUser;
import com.wcc.pojo.enums.UserTypeEnum;
import com.wcc.pojo.vo.CaptchaVO;
import com.wcc.pojo.vo.LoginVO;
import com.wcc.pojo.vo.TokenVO;
import com.wcc.pojo.vo.UserProfileVO;
import com.wcc.server.config.properties.ResumePlusProperties;
import com.wcc.server.mapper.SysAdminMapper;
import com.wcc.server.mapper.SysUserMapper;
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
import org.springframework.util.StringUtils;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class SysUserServiceImpl implements SysUserService {

    private final Producer defaultKaptcha;
    private final RedisUtils redis;
    private final AuthenticationManager authenticationManager;
    private final JwtUtils jwtUtils;
    private final TokenBlacklistService tokenBlacklistService;
    private final RefreshTokenSessionService refreshTokenSessions;
    private final SysUserMapper sysUserMapper;
    private final SysAdminMapper sysAdminMapper;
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
        try {
            String captchaText = defaultKaptcha.createText();
            BufferedImage captchaImage = defaultKaptcha.createImage(captchaText);

            String captchaKey = UUID.randomUUID().toString().replace("-", "");
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            if (!ImageIO.write(captchaImage, "jpg", baos)) {
                throw new IOException("JPEG encoder unavailable");
            }
            String base64Image = Base64.getEncoder().encodeToString(baos.toByteArray());
            List<String> keys = oldCaptchaKey == null
                    ? List.of(RedisKeys.captcha(captchaKey))
                    : List.of(RedisKeys.captcha(captchaKey), RedisKeys.captcha(oldCaptchaKey));
            Long result = redis.executeText(REPLACE_CAPTCHA, keys, captchaText,
                    Long.toString(RedisPolicy.CAPTCHA_TTL.toMillis()));
            if (!Long.valueOf(1).equals(result)) {
                throw new IllegalStateException("Redis 未返回验证码替换结果");
            }
            return CaptchaVO.builder()
                    .captchaKey(captchaKey)
                    .captchaImage("data:image/jpeg;base64," + base64Image)
                    .build();
        } catch (IOException e) {
            throw new BaseException(ErrorCode.SYSTEM_ERROR, "验证码生成失败");
        }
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

        String roleName = roleCodeToName(loginUser.getUserType().getCode());
        TokenVO tokens = issueTokenPair(userId, roleName);

        log.info("登录成功: userId={}, role={}", userId, roleName);
        return LoginVO.builder()
                .token(tokens.getToken())
                .refreshToken(tokens.getRefreshToken())
                .userId(userId)
                .userName(loginUser.getUsername())
                .avatar(loginUser.getAvatar())
                .userType(loginUser.getUserType().getCode())
                .adminType(loadAdminType(userId, loginUser.getUserType()))
                .build();
    }

    @Override
    public LoginVO register(RegisterDTO dto) {
        validateCaptcha(dto.getCaptchaKey(), dto.getCaptchaCode());

        if (!dto.getPassword().equals(dto.getConfirmPassword())) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "两次密码不一致");
        }
        if (dto.getUserType() == null || (dto.getUserType() != 1 && dto.getUserType() != 2)) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "用户类型不正确");
        }

        Long existCount = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUserName, dto.getUsername())
                        .eq(SysUser::getIsDeleted, (byte) 0));
        if (existCount != null && existCount > 0) {
            throw new BaseException(ErrorCode.DUPLICATE_NAME, "用户名已存在");
        }

        SysUser newUser = SysUser.builder()
                .userName(dto.getUsername())
                .passWord(passwordEncoder.encode(dto.getPassword()))
                .userType(dto.getUserType() == 1 ? UserTypeEnum.JOB_SEEKER : UserTypeEnum.RECRUITER)
                .status((byte) 1)
                .createTime(LocalDateTime.now())
                .updateTime(LocalDateTime.now())
                .isDeleted((byte) 0)
                .build();
        sysUserMapper.insert(newUser);

        String roleName = roleCodeToName(dto.getUserType());
        TokenVO tokens = issueTokenPair(newUser.getId(), roleName);

        log.info("注册成功: userId={}, username={}", newUser.getId(), dto.getUsername());
        return LoginVO.builder()
                .token(tokens.getToken())
                .refreshToken(tokens.getRefreshToken())
                .userId(newUser.getId())
                .userName(newUser.getUserName())
                .avatar(null)
                .userType(dto.getUserType())
                .build();
    }

    @Override
    public void changePassword(PasswordChangeDTO dto, String rawToken) {
        if (!dto.getNewPassword().equals(dto.getConfirmPassword())) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "两次密码不一致");
        }

        Long userId = com.wcc.common.context.UserContext.getUserId();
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

        // 重查用户：角色变更/账号禁用最迟 7 天内生效（无需等 Refresh Token 自然过期）
        SysUser sysUser = sysUserMapper.selectById(userId);
        if (sysUser == null || sysUser.getStatus() != 1) {
            throw new BaseException(ErrorCode.UNAUTHENTICATED, "账号不可用，请重新登录");
        }

        String roleName = roleCodeToName(sysUser.getUserType().getCode());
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

    /**
     * 签发双 Token（Access 2h + Refresh 7d），并把 Refresh Token 会话写入 Redis
     */
    private TokenVO issueTokenPair(Long userId, String role) {
        return refreshTokenSessions.create(userId, role);
    }

    /** 踢掉该用户所有设备的 Refresh Token 会话。 */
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
                .userType(user.getUserType().getCode())
                .gender(user.getGender())
                .birthDate(user.getBirthDate())
                .phone(user.getPhone())
                .build();
    }

    @Override
    public void updateProfile(Long userId, UserProfileUpdateDTO dto) {
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BaseException(ErrorCode.USER_NOT_FOUND, "用户不存在");
        }
        if (dto.getGender() != null && (dto.getGender() < 0 || dto.getGender() > 2)) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "性别取值不正确");
        }
        if (dto.getBirthDate() != null && dto.getBirthDate().isAfter(LocalDate.now())) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "出生日期不能晚于今天");
        }
        String phone = dto.getPhone();
        if (phone != null && !phone.isBlank() && !phone.matches("^1\\d{10}$")) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "手机号格式不正确");
        }
        user.setGender(dto.getGender() == null ? 0 : dto.getGender());
        user.setBirthDate(dto.getBirthDate());
        user.setPhone((phone == null || phone.isBlank()) ? null : phone);
        user.setUpdateTime(LocalDateTime.now());
        sysUserMapper.updateById(user);
        log.info("个人资料更新: userId={}", userId);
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

    // ==================== 内部方法 ====================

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

    private String roleCodeToName(Integer code) {
        return switch (code) {
            case 1 -> "APPLICANT";
            case 2 -> "RECRUITER";
            case 3 -> "ADMIN";
            default -> throw new IllegalArgumentException("未知用户类型: " + code);
        };
    }

    /** 管理员登录时加载职能类型（sys_admin.admin_type），非管理员返回 null */
    private Integer loadAdminType(Long userId, UserTypeEnum userType) {
        if (userType != UserTypeEnum.ADMIN) {
            return null;
        }
        SysAdmin admin = sysAdminMapper.selectOne(
                new LambdaQueryWrapper<SysAdmin>()
                        .eq(SysAdmin::getUserId, userId)
                        .eq(SysAdmin::getIsDeleted, (byte) 0));
        return admin == null || admin.getAdminType() == null ? null : admin.getAdminType().getCode();
    }
}
