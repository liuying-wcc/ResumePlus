package com.wcc.server.controller;

import com.wcc.common.result.Result;
import com.wcc.pojo.dto.LoginDTO;
import com.wcc.pojo.dto.PasswordChangeDTO;
import com.wcc.pojo.dto.RegisterDTO;
import com.wcc.pojo.vo.CaptchaVO;
import com.wcc.pojo.vo.LoginVO;
import com.wcc.server.config.AuditLog;
import com.wcc.server.config.RateLimit;
import com.wcc.server.service.SysUserService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
    public Result<CaptchaVO> captcha() {
        return Result.ok(sysUserService.generateCaptcha());
    }

    /**
     * 登录
     */
    @PostMapping("/login")
    @RateLimit(key = "login:{ip}", limit = 5, window = 60)
    @AuditLog("用户登录")
    public Result<LoginVO> login(@RequestBody LoginDTO dto) {
        return Result.ok(sysUserService.login(dto));
    }

    /**
     * 注册（注册成功自动登录返回 Token）
     */
    @PostMapping("/register")
    @RateLimit(key = "register:{ip}", limit = 5, window = 60)
    public Result<LoginVO> register(@RequestBody RegisterDTO dto) {
        return Result.ok(sysUserService.register(dto));
    }

    /**
     * 修改密码（需登录，成功后当前 Token 加入 Redis 黑名单）
     */
    @PostMapping("/password/change")
    public Result<?> changePassword(@RequestBody PasswordChangeDTO dto,
                                    HttpServletRequest request) {
        sysUserService.changePassword(dto, extractTokenFromRequest(request));
        return Result.ok("密码修改成功，请重新登录");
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
