package com.wcc.pojo.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class LoginDTO implements Serializable {

    /** 用户名/手机号 */
    private String username;

    /** 密码（明文，HTTPS 传输） */
    private String password;

    /** 验证码 key（获取验证码图片时返回的 UUID） */
    private String captchaKey;

    /** 验证码内容 */
    private String captchaCode;
}
