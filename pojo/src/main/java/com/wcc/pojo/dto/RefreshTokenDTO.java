package com.wcc.pojo.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * Refresh Token 请求体（/auth/refresh 与 /auth/logout 共用）
 */
@Data
public class RefreshTokenDTO implements Serializable {

    /** Refresh Token */
    private String refreshToken;
}
