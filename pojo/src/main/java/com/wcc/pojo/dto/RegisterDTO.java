package com.wcc.pojo.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.io.Serializable;

@Data
public class RegisterDTO implements Serializable {

    /** 用户名/手机号 */
    private String username;

    /** 密码 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    /** 确认密码 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String confirmPassword;

    /** 验证码 key */
    private String captchaKey;

    /** 验证码内容 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String captchaCode;

    /** 用户类型（1=求职者, 2=招聘者） */
    private Integer userType;
}
