package com.wcc.server.utils;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * Redis 基础操作与通用防穿透/防击穿缓存工具；
 * 业务键统一由 RedisKeys 生成并经白名单校验，业务流程仍由服务层负责。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisUtils {

    private static final String NULL_SENTINEL = "__RESUMEPLUS_NULL__";

    private static final DefaultRedisScript<Long> INCREMENT_SCRIPT = script("increment_with_ttl.lua", Long.class);
    private static final DefaultRedisScript<Long> ACQUIRE_LOCK_SCRIPT = script("acquire_lock.lua", Long.class);
    private static final DefaultRedisScript<Long> RELEASE_LOCK_SCRIPT = script("release_lock.lua", Long.class);
    private static final StringRedisSerializer SCRIPT_STRINGS = new StringRedisSerializer();

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    public void set(String key, Object value, Duration ttl) {
        requireTtl(ttl);
        Assert.notNull(value, "Redis value must not be null");
        redisTemplate.opsForValue().set(RedisKeys.requireValid(key), value, ttl);
    }

    public boolean exists(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.requireValid(key)));
    }

    /** 精准删除一个或多个业务缓存键（Cache-Aside 写后失效）。 */
    public void delete(String... keys) {
        if (keys == null || keys.length == 0) return;
        List<String> validKeys = Arrays.stream(keys)
                .filter(k -> k != null && !k.isBlank())
                .map(RedisKeys::requireValid)
                .toList();
        if (!validKeys.isEmpty()) {
            redisTemplate.delete(validKeys);
        }
    }

    /** 若当前存在活跃事务，则在事务提交后精准删缓存（避免回滚误删与未提交脏读）；否则立即删除。 */
    public void evictAfterCommit(String... keys) {
        if (keys == null || keys.length == 0) return;
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            String[] copy = Arrays.copyOf(keys, keys.length);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    delete(copy);
                }
            });
            return;
        }
        delete(keys);
    }

    /**
     * 通用读缓存封装：同时解决「缓存穿透」与「缓存击穿」，并附带 0%~10% 随机过期抖动防雪崩。
     * <ul>
     *   <li><b>防缓存穿透</b>：源数据返回 {@code null} 时写入空值哨兵（短 TTL {@link RedisPolicy#CACHE_NULL_TTL}），后续请求直接拦截返回 {@code null}，不穿透数据库。</li>
     *   <li><b>防缓存击穿</b>：缓存未命中时通过分布式互斥锁（{@code SET NX PX}）+ 双重检查（Double-Check）+ Lua 原子安全解锁，确保热点键失效瞬间仅单线程回源重建，其余并发线程短暂退避等待后复用新缓存。</li>
     * </ul>
     */
    public <T> T getOrLoad(String key,
                           String lockKey,
                           TypeReference<T> typeRef,
                           Duration ttl,
                           Supplier<T> loader) {
        RedisKeys.requireValid(key);
        RedisKeys.requireValid(lockKey);
        requireTtl(ttl);
        Assert.notNull(typeRef, "typeRef must not be null");
        Assert.notNull(loader, "loader must not be null");

        // 1. 快速路径：首次读缓存
        CacheHit<T> first = readCache(key, typeRef);
        if (first.hit()) {
            return first.value();
        }

        // 2. 缓存未命中：互斥抢锁重建（防击穿）
        String lockToken = UUID.randomUUID().toString();
        for (int attempt = 0; attempt < RedisPolicy.CACHE_LOCK_MAX_RETRIES; attempt++) {
            if (tryAcquireLock(lockKey, lockToken, RedisPolicy.CACHE_LOCK_TTL)) {
                try {
                    // Double-Check：抢到锁后再次查缓存，避免前一个持锁线程刚完成重建
                    CacheHit<T> recheck = readCache(key, typeRef);
                    if (recheck.hit()) {
                        return recheck.value();
                    }
                    T loaded = loader.get();
                    if (loaded == null) {
                        // 空值占位短 TTL（防穿透）
                        redisTemplate.opsForValue().set(key, NULL_SENTINEL, RedisPolicy.CACHE_NULL_TTL);
                        return null;
                    }
                    redisTemplate.opsForValue().set(key, loaded, withJitter(ttl));
                    return loaded;
                } finally {
                    releaseLock(lockKey, lockToken);
                }
            }

            // 未抢到锁：短暂退避后重试读缓存
            try {
                Thread.sleep(RedisPolicy.CACHE_LOCK_WAIT_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            CacheHit<T> retry = readCache(key, typeRef);
            if (retry.hit()) {
                return retry.value();
            }
        }

        // 极端等待超时兜底：回源一次避免请求饿死
        log.warn("缓存重建等待锁超时，回源加载: key={}", key);
        return loader.get();
    }

    /** 原子递增并在无 TTL 时设置窗口；后续递增不会延长已有窗口。 */
    public long increment(String key, Duration ttl) {
        requireTtl(ttl);
        Long count = executeText(INCREMENT_SCRIPT, List.of(key), Long.toString(ttl.toMillis()));
        Assert.state(count != null, "Redis did not return a counter");
        return count;
    }

    /** 脚本 ARGV 和返回字符串使用原始 UTF-8；脚本存储的数据必须遵循模板的 JSON 编码。 */
    @SuppressWarnings("unchecked")
    public <T> T executeText(RedisScript<T> script, List<String> keys, String... args) {
        // Spring 对 Long 直接返回，对 List 递归解码字节元素；此 serializer 仅处理其中的字符串。
        RedisSerializer<T> results = (RedisSerializer<T>) (RedisSerializer<?>) SCRIPT_STRINGS;
        keys.forEach(RedisKeys::requireValid);
        return redisTemplate.execute(script, SCRIPT_STRINGS, results, keys, (Object[]) args);
    }

    public static <T> DefaultRedisScript<T> script(String name, Class<T> resultType) {
        DefaultRedisScript<T> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("scripts/" + name));
        script.setResultType(resultType);
        return script;
    }

    private <T> CacheHit<T> readCache(String key, TypeReference<T> typeRef) {
        Object raw = redisTemplate.opsForValue().get(key);
        if (raw == null) {
            return CacheHit.miss();
        }
        if (NULL_SENTINEL.equals(raw)) {
            return CacheHit.ofNull();
        }
        try {
            return CacheHit.ofValue(objectMapper.convertValue(raw, typeRef));
        } catch (IllegalArgumentException e) {
            // 缓存结构升级导致反序列化不兼容时主动清旧键并回源重建
            log.warn("缓存反序列化失败，自动清理旧键重建: key={}, err={}", key, e.getMessage());
            redisTemplate.delete(key);
            return CacheHit.miss();
        }
    }

    private boolean tryAcquireLock(String lockKey, String token, Duration ttl) {
        Long acquired = executeText(ACQUIRE_LOCK_SCRIPT, List.of(lockKey), token, Long.toString(ttl.toMillis()));
        return Long.valueOf(1).equals(acquired);
    }

    private void releaseLock(String lockKey, String token) {
        try {
            executeText(RELEASE_LOCK_SCRIPT, List.of(lockKey), token);
        } catch (Exception e) {
            log.warn("释放缓存互斥锁异常: lockKey={}, err={}", lockKey, e.getMessage());
        }
    }

    /** 追加 0%~10% 随机抖动，避免大批量缓存同时过期引发雪崩。 */
    private static Duration withJitter(Duration base) {
        long baseMs = base.toMillis();
        long maxJitter = Math.max(1000L, baseMs / 10);
        long jitter = ThreadLocalRandom.current().nextLong(maxJitter + 1);
        return Duration.ofMillis(baseMs + jitter);
    }

    private static void requireTtl(Duration ttl) {
        Assert.notNull(ttl, "TTL must not be null");
        Assert.isTrue(!ttl.isNegative() && ttl.toMillis() > 0, "TTL must be at least one millisecond");
    }

    private record CacheHit<T>(boolean hit, T value) {
        static <T> CacheHit<T> miss() { return new CacheHit<>(false, null); }
        static <T> CacheHit<T> ofNull() { return new CacheHit<>(true, null); }
        static <T> CacheHit<T> ofValue(T value) { return new CacheHit<>(true, value); }
    }
}
