package com.wcc.server.security;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.vo.TokenVO;
import com.wcc.server.utils.RedisKeys;
import com.wcc.server.utils.RedisPolicy;
import com.wcc.server.utils.RedisUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

/** Refresh Token 会话及幂等轮换；有效性同时检查会话键和用户会话集合。 */
@Service
@RequiredArgsConstructor
public class RefreshTokenSessionService {

    private static final DefaultRedisScript<Long> CREATE_SCRIPT = RedisUtils.script("create_refresh.lua", Long.class);
    private static final DefaultRedisScript<List> ROTATE_SCRIPT = RedisUtils.script("rotate_refresh.lua", List.class);
    private static final DefaultRedisScript<String> REVOKE_SCRIPT = RedisUtils.script("revoke_refresh.lua", String.class);
    private static final DefaultRedisScript<Long> REVOKE_ALL_SCRIPT = RedisUtils.script("revoke_all_refresh.lua", Long.class);

    private final RedisUtils redis;
    private final JwtUtils jwtUtils;

    public TokenVO create(Long userId, String role) {
        TokenVO tokens = tokenPair(userId, role);
        String refreshTokenId = jwtUtils.getTokenId(tokens.getRefreshToken());
        long ttl = remainingMillis(tokens);
        redis.executeText(CREATE_SCRIPT,
                List.of(RedisKeys.refreshToken(refreshTokenId), RedisKeys.userSessions(userId)),
                userId.toString(), refreshTokenId, Long.toString(ttl));
        return tokens;
    }

    public TokenVO rotate(Long userId, String oldRefreshTokenId, String role) {
        TokenVO candidate = tokenPair(userId, role);
        String newRefreshTokenId = jwtUtils.getTokenId(candidate.getRefreshToken());
        // Lua 一次完成校验、保存结果和替换会话；并发调用返回同一 token 对。
        List<?> result = redis.executeText(ROTATE_SCRIPT,
                List.of(RedisKeys.refreshToken(oldRefreshTokenId), RedisKeys.refreshGrace(oldRefreshTokenId),
                        RedisKeys.refreshToken(newRefreshTokenId), RedisKeys.userSessions(userId)),
                userId.toString(), newRefreshTokenId, candidate.getToken(), candidate.getRefreshToken(),
                String.valueOf(remainingMillis(candidate)), String.valueOf(RedisPolicy.REFRESH_GRACE_TTL.toMillis()),
                oldRefreshTokenId, String.valueOf(System.currentTimeMillis()));
        if (result == null || result.size() != 2) {
            throw new BaseException(ErrorCode.UNAUTHENTICATED, "登录已过期，请重新登录");
        }
        return new TokenVO((String) result.get(0), (String) result.get(1));
    }

    /** 返回并发轮换签发的 Access Token，供调用方一起加入黑名单。 */
    public String revoke(Long userId, String refreshTokenId) {
        return redis.executeText(REVOKE_SCRIPT,
                List.of(RedisKeys.refreshToken(refreshTokenId), RedisKeys.refreshGrace(refreshTokenId),
                        RedisKeys.userSessions(userId)), refreshTokenId, userId.toString(), RedisKeys.REFRESH_TOKEN_PREFIX);
    }

    public void revokeAll(Long userId) {
        redis.executeText(REVOKE_ALL_SCRIPT, List.of(RedisKeys.userSessions(userId)), RedisKeys.REFRESH_TOKEN_PREFIX);
    }

    private TokenVO tokenPair(Long userId, String role) {
        return new TokenVO(jwtUtils.generateAccessToken(userId, role),jwtUtils.generateRefreshToken(userId, role));
    }

    private long remainingMillis(TokenVO tokens) {
        // 与实际 JWT 有效期一致，避免配置变化后 Redis 仍写死为 7 天。
        return Math.max(1, jwtUtils.getExpirationFromToken(tokens.getRefreshToken()).getTime()
                - System.currentTimeMillis());
    }

}
