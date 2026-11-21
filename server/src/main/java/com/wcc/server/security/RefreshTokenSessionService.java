package com.wcc.server.security;

import com.wcc.common.exception.BaseException;
import com.wcc.pojo.vo.TokenVO;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Refresh Token 会话及幂等轮换；有效性同时检查会话键和用户会话集合。 */
@Service
@RequiredArgsConstructor
public class RefreshTokenSessionService {

    private static final String REFRESH_PREFIX = "auth:refresh:";
    private static final String SESSIONS_PREFIX = "auth:sessions:";
    private static final String GRACE_PREFIX = "auth:refresh-grace:";
    private static final long GRACE_MILLIS = 30_000;
    private static final DefaultRedisScript<List> ROTATE_SCRIPT = script("rotate_refresh.lua", List.class);
    private static final DefaultRedisScript<String> REVOKE_SCRIPT = script("revoke_refresh.lua", String.class);

    private final StringRedisTemplate redis;
    private final JwtUtils jwtUtils;

    public TokenVO create(Long userId, String role) {
        TokenVO tokens = tokenPair(userId, role);
        String jti = jwtUtils.getJtiFromToken(tokens.getRefreshToken());
        long ttl = remainingMillis(tokens);
        redis.opsForValue().set(REFRESH_PREFIX + jti, userId.toString(), ttl, TimeUnit.MILLISECONDS);
        redis.opsForSet().add(SESSIONS_PREFIX + userId, jti);
        redis.expire(SESSIONS_PREFIX + userId, ttl, TimeUnit.MILLISECONDS);
        return tokens;
    }

    public TokenVO rotate(Long userId, String oldJti, String role) {
        TokenVO candidate = tokenPair(userId, role);
        String newJti = jwtUtils.getJtiFromToken(candidate.getRefreshToken());
        // Lua 一次完成校验、保存结果和替换会话；并发调用返回同一 token 对。
        List<?> result = redis.execute(ROTATE_SCRIPT,
                List.of(REFRESH_PREFIX + oldJti, GRACE_PREFIX + oldJti,
                        REFRESH_PREFIX + newJti, SESSIONS_PREFIX + userId),
                userId.toString(), newJti, candidate.getToken(), candidate.getRefreshToken(),
                String.valueOf(remainingMillis(candidate)), String.valueOf(GRACE_MILLIS),
                oldJti, String.valueOf(System.currentTimeMillis()));
        if (result == null || result.size() != 2) {
            throw new BaseException("登录已过期，请重新登录", 401);
        }
        return new TokenVO((String) result.get(0), (String) result.get(1));
    }

    /** 返回并发轮换签发的 Access Token，供调用方一起加入黑名单。 */
    public String revoke(Long userId, String jti) {
        return redis.execute(REVOKE_SCRIPT,
                List.of(REFRESH_PREFIX + jti, GRACE_PREFIX + jti, SESSIONS_PREFIX + userId),
                jti, userId.toString());
    }

    public void revokeAll(Long userId) {
        String sessionsKey = SESSIONS_PREFIX + userId;
        Set<String> jtis = redis.opsForSet().members(sessionsKey);
        // 先撤销有效性依据，避免删除期间的并发轮换漏掉后继 token。
        redis.delete(sessionsKey);
        if (jtis != null && !jtis.isEmpty()) {
            redis.delete(jtis.stream().map(jti -> REFRESH_PREFIX + jti).toList());
        }
    }

    private TokenVO tokenPair(Long userId, String role) {
        return new TokenVO(jwtUtils.generateAccessToken(userId, role),
                jwtUtils.generateRefreshToken(userId, role));
    }

    private long remainingMillis(TokenVO tokens) {
        // 与实际 JWT 有效期一致，避免配置变化后 Redis 仍写死为 7 天。
        return Math.max(1, jwtUtils.getExpirationFromToken(tokens.getRefreshToken()).getTime()
                - System.currentTimeMillis());
    }

    private static <T> DefaultRedisScript<T> script(String name, Class<T> resultType) {
        DefaultRedisScript<T> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("scripts/" + name));
        script.setResultType(resultType);
        return script;
    }
}
