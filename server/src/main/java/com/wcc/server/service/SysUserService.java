package com.wcc.server.service;

import com.wcc.pojo.dto.LoginDTO;
import com.wcc.pojo.dto.PasswordChangeDTO;
import com.wcc.pojo.dto.RefreshTokenDTO;
import com.wcc.pojo.dto.RegisterDTO;
import com.wcc.pojo.dto.UserProfileUpdateDTO;
import com.wcc.pojo.vo.CaptchaVO;
import com.wcc.pojo.vo.LoginVO;
import com.wcc.pojo.vo.TokenVO;
import com.wcc.pojo.vo.UserProfileVO;
import org.springframework.web.multipart.MultipartFile;

public interface SysUserService {

    /**
     * 生成验证码（存 Redis，5 分钟有效）；刷新时原子删除旧验证码。
     */
    CaptchaVO generateCaptcha(String oldCaptchaKey);

    /**
     * 登录：校验验证码 → Spring Security 认证 → 签发双 Token（Access 2h + Refresh 7d）
     */
    LoginVO login(LoginDTO dto);

    /**
     * 注册：校验验证码/密码一致/用户名唯一 → BCrypt 加密建用户 → 自动登录签发双 Token
     */
    LoginVO register(RegisterDTO dto);

    /**
     * 刷新 Token：校验 Refresh Token（签名/过期/typ）→ 轮换签发新 token 对。
     * 旧 Refresh Token 用 DEL 原子抢占实现单次使用，30s 宽限期兜底多标签页并发刷新。
     */
    TokenVO refresh(RefreshTokenDTO dto);

    /**
     * 登出：拉黑当前 Access Token + 删除当前设备 Refresh Token 会话（幂等，永不抛错）
     */
    void logout(String accessToken, String refreshToken);

    /**
     * 修改密码：校验旧密码 → 更新 → 当前 JWT 加入 Redis 黑名单 + 踢掉该用户所有设备会话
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
