package com.wcc.server.service;

import com.wcc.pojo.dto.LoginDTO;
import com.wcc.pojo.dto.PasswordChangeDTO;
import com.wcc.pojo.dto.RegisterDTO;
import com.wcc.pojo.dto.UserProfileUpdateDTO;
import com.wcc.pojo.vo.CaptchaVO;
import com.wcc.pojo.vo.LoginVO;
import com.wcc.pojo.vo.UserProfileVO;
import org.springframework.web.multipart.MultipartFile;

public interface SysUserService {

    /**
     * 生成验证码（存 Redis，5 分钟有效）
     */
    CaptchaVO generateCaptcha();

    /**
     * 登录：校验验证码 → Spring Security 认证 → 签发 JWT
     */
    LoginVO login(LoginDTO dto);

    /**
     * 注册：校验验证码/密码一致/用户名唯一 → BCrypt 加密建用户 → 自动登录签发 JWT
     */
    LoginVO register(RegisterDTO dto);

    /**
     * 修改密码：校验旧密码 → 更新 → 当前 JWT 加入 Redis 黑名单强制重新登录
     */
    void changePassword(PasswordChangeDTO dto, String rawToken);

    /**
     * 获取当前用户个人资料
     */
    UserProfileVO getProfile(Long userId);

    /**
     * 更新当前用户个人资料（性别/出生日期/手机号）
     */
    void updateProfile(Long userId, UserProfileUpdateDTO dto);

    /**
     * 上传头像：校验图片 → 存本地磁盘 → 更新 sys_user.avatar → 返回可访问 URL
     */
    String uploadAvatar(Long userId, MultipartFile file);
}
