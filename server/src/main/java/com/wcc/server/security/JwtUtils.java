package com.wcc.server.security;

import com.wcc.server.config.properties.JwtProperties;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtUtils {

    /** Token 类型：访问令牌（日常请求携带） */
    public static final String TYPE_ACCESS = "access";
    /** Token 类型：刷新令牌（仅 /auth/refresh 使用） */
    public static final String TYPE_REFRESH = "refresh";

    private final SecretKey key;
    private final long expiration;
    private final long refreshExpiration;

    public JwtUtils(JwtProperties properties) {
        this.key = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
        this.expiration = properties.getExpiration();
        this.refreshExpiration = properties.getRefreshExpiration();
    }

    /**
     * 生成 Access Token（typ=access，有效期 2h，日常请求携带）
     *
     * @param userId 用户 ID
     * @param role   角色标识（如 "ADMIN"、"RECRUITER"、"APPLICANT"）
     */
    public String generateAccessToken(Long userId, String role) {
        return buildToken(userId, role, TYPE_ACCESS, expiration);
    }

    /**
     * 生成 Refresh Token（typ=refresh，有效期 7 天，仅用于 /auth/refresh 换新 token）
     */
    public String generateRefreshToken(Long userId, String role) {
        return buildToken(userId, role, TYPE_REFRESH, refreshExpiration);
    }

    private String buildToken(Long userId, String role, String type, long ttlMillis) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + ttlMillis);

        return Jwts.builder()
                .id(UUID.randomUUID().toString().replace("-", ""))
                .subject(String.valueOf(userId))
                .claim("role", role)
                .claim("typ", type)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(key)
                .compact();
    }

    /**
     * 从 Token 中解析 Claims
     */
    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * 从 Token 中获取唯一编号；JWT 标准字段名仍为 jti
     */
    public String getTokenId(String token) {
        return parseToken(token).getId();
    }

    /**
     * 从 Token 中获取用户 ID
     */
    public Long getUserIdFromToken(String token) {
        return Long.parseLong(parseToken(token).getSubject());
    }

    /**
     * 从 Token 中获取角色
     */
    public String getRoleFromToken(String token) {
        return parseToken(token).get("role", String.class);
    }

    /**
     * 从 Token 中获取类型（access / refresh）
     */
    public String getTokenType(String token) {
        return parseToken(token).get("typ", String.class);
    }

    /**
     * 是否为 Refresh Token（禁止充当 Access Token 使用）
     */
    public boolean isRefreshToken(String token) {
        return TYPE_REFRESH.equals(getTokenType(token));
    }

    /**
     * 获取 Token 的过期时间
     */
    public Date getExpirationFromToken(String token) {
        return parseToken(token).getExpiration();
    }

    /**
     * 校验 Token 是否有效（签名 + 过期时间，不区分类型）
     */
    public boolean validateToken(String token) {
        try {
            parseToken(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
