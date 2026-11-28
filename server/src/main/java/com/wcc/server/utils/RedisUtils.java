package com.wcc.server.utils;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Redis 基础操作；业务键由 RedisKeys 生成，业务流程仍由服务层负责。 */
@Component
@RequiredArgsConstructor
public class RedisUtils {

    private static final DefaultRedisScript<Long> INCREMENT_SCRIPT = script("increment_with_ttl.lua", Long.class);
    private static final StringRedisSerializer SCRIPT_STRINGS = new StringRedisSerializer();

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    public void set(String key, Object value) {
        Assert.notNull(value, "Redis value must not be null");
        redisTemplate.opsForValue().set(key, value);
    }

    public void set(String key, Object value, Duration ttl) {
        requireTtl(ttl);
        Assert.notNull(value, "Redis value must not be null");
        redisTemplate.opsForValue().set(key, value, ttl);
    }

    public Object get(String key) {
        return redisTemplate.opsForValue().get(key);
    }

    public <T> T get(String key, Class<T> type) {
        Object value = get(key);
        return value == null ? null : objectMapper.convertValue(value, type);
    }

    public <T> T get(String key, TypeReference<T> type) {
        Object value = get(key);
        return value == null ? null : objectMapper.convertValue(value, type);
    }

    public boolean exists(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    public boolean delete(String key) {
        return Boolean.TRUE.equals(redisTemplate.delete(key));
    }

    public long delete(Collection<String> keys) {
        if (keys.isEmpty()) return 0;
        Long deleted = redisTemplate.delete(keys);
        return deleted == null ? 0 : deleted;
    }

    public boolean expire(String key, Duration ttl) {
        requireTtl(ttl);
        return Boolean.TRUE.equals(redisTemplate.expire(key, ttl));
    }

    /** 返回毫秒；-1 表示无过期时间，-2 表示键不存在。 */
    public long ttlMillis(String key) {
        Long ttl = redisTemplate.getExpire(key, TimeUnit.MILLISECONDS);
        Assert.state(ttl != null, "Redis did not return a TTL");
        return ttl;
    }

    /** 原子递增并在无 TTL 时设置窗口；后续递增不会延长已有窗口。 */
    public long increment(String key, Duration ttl) {
        requireTtl(ttl);
        Long count = executeText(INCREMENT_SCRIPT, List.of(key), Long.toString(ttl.toMillis()));
        Assert.state(count != null, "Redis did not return a counter");
        return count;
    }

    public long addToSet(String key, Object... members) {
        if (members.length == 0) return 0;
        Long added = redisTemplate.opsForSet().add(key, members);
        return added == null ? 0 : added;
    }

    public long removeFromSet(String key, Object... members) {
        if (members.length == 0) return 0;
        Long removed = redisTemplate.opsForSet().remove(key, members);
        return removed == null ? 0 : removed;
    }

    public boolean isSetMember(String key, Object member) {
        return Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(key, member));
    }

    public <T> Set<T> setMembers(String key, Class<T> type) {
        Set<Object> members = redisTemplate.opsForSet().members(key);
        if (members == null) return Collections.emptySet();
        Set<T> result = new LinkedHashSet<>();
        members.forEach(member -> result.add(objectMapper.convertValue(member, type)));
        return result;
    }

    public long rightPush(String key, Object... values) {
        Assert.notEmpty(values, "List values must not be empty");
        Long size = redisTemplate.opsForList().rightPushAll(key, values);
        return size == null ? 0 : size;
    }

    public <T> T leftPop(String key, Class<T> type) {
        Object value = redisTemplate.opsForList().leftPop(key);
        return value == null ? null : objectMapper.convertValue(value, type);
    }

    public <T> List<T> listRange(String key, long start, long end, Class<T> type) {
        List<Object> values = redisTemplate.opsForList().range(key, start, end);
        if (values == null) return List.of();
        return values.stream().map(value -> objectMapper.convertValue(value, type)).toList();
    }

    /** 脚本 ARGV 和返回字符串使用原始 UTF-8；脚本存储的数据必须遵循模板的 JSON 编码。 */
    @SuppressWarnings("unchecked")
    public <T> T executeText(RedisScript<T> script, List<String> keys, String... args) {
        // Spring 对 Long 直接返回，对 List 递归解码字节元素；此 serializer 仅处理其中的字符串。
        RedisSerializer<T> results = (RedisSerializer<T>) (RedisSerializer<?>) SCRIPT_STRINGS;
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
