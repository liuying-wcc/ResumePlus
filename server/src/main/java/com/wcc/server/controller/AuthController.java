package com.wcc.server.controller;

import com.wcc.common.result.Result;
import com.wcc.pojo.dto.LoginDTO;
import com.wcc.pojo.dto.PasswordChangeDTO;
import com.wcc.pojo.dto.RefreshTokenDTO;
import com.wcc.pojo.dto.RegisterDTO;
import com.wcc.pojo.vo.CaptchaVO;
import com.wcc.pojo.vo.LoginVO;
import com.wcc.pojo.vo.TokenVO;
import com.wcc.server.annotation.AuditLog;
import com.wcc.server.annotation.RateLimit;
import com.wcc.server.utils.RedisKeys;
import com.wcc.server.utils.RedisPolicy;
import com.wcc.server.service.SysUserService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口（薄编排层，业务逻辑在 SysUserService）
 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final SysUserService sysUserService;

    /**
     * 获取验证码
     */
    @GetMapping("/captcha")
    @RateLimit(key = RedisKeys.CAPTCHA_RATE, limit = RedisPolicy.CAPTCHA_LIMIT, window = RedisPolicy.RATE_WINDOW_SECONDS)
    public Result<CaptchaVO> captcha(@RequestParam(value = "oldCaptchaKey", required = false) String oldCaptchaKey) {
        return Result.ok(sysUserService.generateCaptcha(oldCaptchaKey));
    }

    /**
     * 登录
     */
    @PostMapping("/login")
    @RateLimit(key = RedisKeys.LOGIN_RATE, limit = RedisPolicy.LOGIN_LIMIT, window = RedisPolicy.RATE_WINDOW_SECONDS)
    @AuditLog("用户登录")
    public Result<LoginVO> login(@RequestBody LoginDTO dto) {
        return Result.ok(sysUserService.login(dto));
    }

    /**
     * 注册（注册成功自动登录返回 Token）
     */
    @PostMapping("/register")
    @RateLimit(key = RedisKeys.REGISTER_RATE, limit = RedisPolicy.REGISTER_LIMIT, window = RedisPolicy.RATE_WINDOW_SECONDS)
    public Result<LoginVO> register(@RequestBody RegisterDTO dto) {
        return Result.ok(sysUserService.register(dto));
    }

    /**
     * 修改密码（需登录，成功后当前 Token 加入 Redis 黑名单 + 踢掉所有设备会话）
     */
    @PostMapping("/password/change")
    public Result<?> changePassword(@RequestBody PasswordChangeDTO dto,
                                    HttpServletRequest request) {
        sysUserService.changePassword(dto, extractTokenFromRequest(request));
        return Result.ok("密码修改成功，请重新登录");
    }

    /**
     * 刷新 Token（Access 过期后用 Refresh Token 换新 token 对，轮换签发）
     */
    @PostMapping("/refresh")
    @RateLimit(key = RedisKeys.REFRESH_RATE, limit = RedisPolicy.REFRESH_LIMIT, window = RedisPolicy.RATE_WINDOW_SECONDS)
    public Result<TokenVO> refresh(@RequestBody RefreshTokenDTO dto) {
        return Result.ok(sysUserService.refresh(dto));
    }

    /**
     * 登出（拉黑当前 Access Token + 删除当前设备 Refresh Token 会话，幂等）
     */
    @PostMapping("/logout")
    @AuditLog("用户登出")
    public Result<?> logout(@RequestBody(required = false) RefreshTokenDTO dto,
                            HttpServletRequest request) {
        sysUserService.logout(
                extractTokenFromRequest(request),
                dto == null ? null : dto.getRefreshToken());
        return Result.ok("登出成功");
    }

    /**
     * 从请求头提取 Bearer Token
     */
    private String extractTokenFromRequest(HttpServletRequest request) {
        String bearer = request.getHeader("Authorization");
        if (bearer != null && bearer.startsWith("Bearer ")) {
            return bearer.substring(7);
        }
        return null;
    }
}
