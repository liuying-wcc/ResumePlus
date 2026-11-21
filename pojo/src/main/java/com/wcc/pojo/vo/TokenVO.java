package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * Token 对（/auth/refresh 刷新接口响应）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TokenVO implements Serializable {

    /** JWT Access Token（有效期 2h，日常请求携带） */
    private String token;

    /** JWT Refresh Token（有效期 7 天，轮换后的新 refresh token） */
    private String refreshToken;
}
