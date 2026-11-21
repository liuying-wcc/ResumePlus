package com.wcc.pojo.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.io.Serializable;

/**
 * Refresh Token 请求体（/auth/refresh 与 /auth/logout 共用）
 */
@Data
public class RefreshTokenDTO implements Serializable {

    /** Refresh Token（WRITE_ONLY 避免序列化进审计日志） */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String refreshToken;
}
