package com.wcc.server.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * JWT 黑名单服务：按 jti 拉黑 token（登出 / 修改密码时使用）。
 * TTL 设为 token 剩余有效期——立即失效，且 token 自然过期时黑名单键同步清理。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenBlacklistService {

    public static final String BLACKLIST_PREFIX = "auth:blacklist:";

    private final StringRedisTemplate stringRedisTemplate;
    private final JwtUtils jwtUtils;

    /**
     * 将 Token 加入黑名单（对无效/已过期 token 静默跳过）
     *
     * @param rawToken 原始 JWT 字符串
     * @return 是否成功拉黑
     */
    public boolean revoke(String rawToken) {
        if (rawToken == null || !jwtUtils.validateToken(rawToken)) {
            return false;
        }
        try {
            String jti = jwtUtils.getJtiFromToken(rawToken);
            long ttl = jwtUtils.getExpirationFromToken(rawToken).getTime() - System.currentTimeMillis();
            if (ttl > 0) {
                stringRedisTemplate.opsForValue().set(
                        BLACKLIST_PREFIX + jti, "1", ttl, TimeUnit.MILLISECONDS);
                log.info("Token 已加入黑名单: jti={}", jti);
                return true;
            }
        } catch (Exception e) {
            log.warn("Token 加入黑名单失败: {}", e.getMessage());
        }
        return false;
    }

    /**
     * jti 是否已被拉黑
     */
    public boolean isBlacklisted(String jti) {
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(BLACKLIST_PREFIX + jti));
    }
}
