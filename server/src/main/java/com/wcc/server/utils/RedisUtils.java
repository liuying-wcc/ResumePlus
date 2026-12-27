package com.wcc.server.utils;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

import java.time.Duration;
import java.util.List;

/** Redis 基础操作；业务键由 RedisKeys 生成，业务流程仍由服务层负责。 */
@Component
@RequiredArgsConstructor
public class RedisUtils {

    private static final DefaultRedisScript<Long> INCREMENT_SCRIPT = script("increment_with_ttl.lua", Long.class);
    private static final StringRedisSerializer SCRIPT_STRINGS = new StringRedisSerializer();

    private final RedisTemplate<String, Object> redisTemplate;

    public void set(String key, Object value, Duration ttl) {
        requireTtl(ttl);
        Assert.notNull(value, "Redis value must not be null");
        redisTemplate.opsForValue().set(RedisKeys.requireValid(key), value, ttl);
    }

    public boolean exists(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.requireValid(key)));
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

    private static void requireTtl(Duration ttl) {
        Assert.notNull(ttl, "TTL must not be null");
        Assert.isTrue(!ttl.isNegative() && ttl.toMillis() > 0, "TTL must be at least one millisecond");
    }
}
