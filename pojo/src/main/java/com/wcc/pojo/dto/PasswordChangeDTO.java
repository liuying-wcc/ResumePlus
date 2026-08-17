package com.wcc.pojo.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.io.Serializable;

@Data
public class PasswordChangeDTO implements Serializable {

    /** 旧密码 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String oldPassword;

    /** 新密码 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String newPassword;

    /** 确认新密码 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String confirmPassword;
}
