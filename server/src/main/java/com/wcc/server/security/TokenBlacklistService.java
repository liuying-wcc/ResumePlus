package com.wcc.server.security;

import com.wcc.server.utils.RedisKeys;
import com.wcc.server.utils.RedisUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * JWT 黑名单服务：按 Token ID 拉黑 Token（登出 / 修改密码时使用）。
 * TTL 设为 token 剩余有效期——立即失效，且 token 自然过期时黑名单键同步清理。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenBlacklistService {

    private final RedisUtils redis;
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
            String accessTokenId = jwtUtils.getTokenId(rawToken);
            long ttl = jwtUtils.getExpirationFromToken(rawToken).getTime() - System.currentTimeMillis();
            if (ttl > 0) {
                redis.set(RedisKeys.revokedToken(accessTokenId), 1, Duration.ofMillis(ttl));
                log.info("Token 已撤销: accessTokenId={}", accessTokenId);
                return true;
            }
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) {
            log.warn("Token 加入黑名单失败: {}", e.getMessage());
        }
        return false;
    }

    /**
     * Token ID 是否已被撤销
     */
    public boolean isBlacklisted(String tokenId) {
        return redis.exists(RedisKeys.revokedToken(tokenId));
    }
}
