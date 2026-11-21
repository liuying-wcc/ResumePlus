package com.wcc.server.service;

import com.wcc.common.exception.BaseException;
import com.wcc.pojo.vo.TokenVO;
import com.wcc.server.config.properties.JwtProperties;
import com.wcc.server.security.JwtUtils;
import com.wcc.server.security.RefreshTokenSessionService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/** 显式指定测试 Redis 端口运行；只清理本测试生成的负数用户和随机 jti。 */
@EnabledIfEnvironmentVariable(named = "TEST_REDIS_PORT", matches = "\\d+")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RefreshTokenSessionServiceTest {

    private LettuceConnectionFactory factory;
    private StringRedisTemplate redis;
    private RefreshTokenSessionService sessions;
    private final JwtUtils jwt = createJwtUtils();
    private final Set<String> jtis = ConcurrentHashMap.newKeySet();
    private Long userId;

    private static JwtUtils createJwtUtils() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("test-only-secret-with-at-least-32-bytes-for-hmac");
        properties.setExpiration(120_000);
        properties.setRefreshExpiration(120_000);
        return new JwtUtils(properties);
    }
    @BeforeAll
    void connect() {
        factory = new LettuceConnectionFactory("127.0.0.1", Integer.parseInt(System.getenv("TEST_REDIS_PORT")));
        factory.afterPropertiesSet();
        redis = new StringRedisTemplate(factory);
        sessions = new RefreshTokenSessionService(redis, jwt);
    }

    @BeforeEach
    void newUser() {
        userId = -Math.abs(System.nanoTime());
    }

    @AfterEach
    void cleanup() {
        sessions.revokeAll(userId);
        for (String jti : jtis) {
            redis.delete("auth:refresh:" + jti);
            redis.delete("auth:refresh-grace:" + jti);
        }
        jtis.clear();
    }

    @AfterAll
    void close() {
        if (factory != null) factory.destroy();
    }

    @Test
    void concurrentRefreshesReturnOnePairAndOneActiveSession() throws Exception {
        TokenVO original = track(sessions.create(userId, "APPLICANT"));
        String oldJti = jwt.getJtiFromToken(original.getRefreshToken());
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CyclicBarrier barrier = new CyclicBarrier(8);
        try {
            var futures = new ArrayList<Future<TokenVO>>();
            for (int i = 0; i < 8; i++) {
                futures.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return track(sessions.rotate(userId, oldJti, "APPLICANT"));
                }));
            }
            TokenVO expected = futures.get(0).get(10, TimeUnit.SECONDS);
            for (Future<TokenVO> future : futures) assertEquals(expected, future.get(10, TimeUnit.SECONDS));
            assertFalse(Boolean.TRUE.equals(redis.hasKey("auth:refresh:" + oldJti)));
            String newJti = jwt.getJtiFromToken(expected.getRefreshToken());
            assertEquals(Set.of(newJti), redis.opsForSet().members("auth:sessions:" + userId));
            Long ttl = redis.getExpire("auth:refresh:" + newJti, TimeUnit.MILLISECONDS);
            assertNotNull(ttl);
            assertTrue(ttl > 0 && ttl <= 120_000, "会话 TTL 应跟随 JWT 配置");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void logoutOfRotatedTokenAlsoRevokesItsSuccessor() {
        String oldJti = jwt.getJtiFromToken(track(sessions.create(userId, "APPLICANT")).getRefreshToken());
        TokenVO rotated = track(sessions.rotate(userId, oldJti, "APPLICANT"));
        assertEquals(rotated.getToken(), sessions.revoke(userId, oldJti));
        assertInvalid(oldJti);
        assertInvalid(jwt.getJtiFromToken(rotated.getRefreshToken()));
    }

    @Test
    void revokingAllSessionsPreventsGraceCacheFromRestoringLogin() {
        String oldJti = jwt.getJtiFromToken(track(sessions.create(userId, "APPLICANT")).getRefreshToken());
        TokenVO rotated = track(sessions.rotate(userId, oldJti, "APPLICANT"));
        sessions.revokeAll(userId);
        assertInvalid(oldJti);
        assertInvalid(jwt.getJtiFromToken(rotated.getRefreshToken()));
    }

    private TokenVO track(TokenVO tokens) {
        jtis.add(jwt.getJtiFromToken(tokens.getRefreshToken()));
        return tokens;
    }

    private void assertInvalid(String jti) {
        BaseException error = assertThrows(BaseException.class, () -> sessions.rotate(userId, jti, "APPLICANT"));
        assertEquals(401, error.getCode());
    }
}
