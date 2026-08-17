package com.wcc.server.config;

import com.wcc.common.context.UserContext;
import com.wcc.common.exception.BaseException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.concurrent.TimeUnit;

/**
 * 接口限流切面（Redis INCR + TTL 实现滑动窗口）
 */
@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class RateLimitAspect {

    private final StringRedisTemplate redis;

    private static final String PREFIX = "rate:";

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint pjp, RateLimit rateLimit) throws Throwable {
        String key = resolveKey(rateLimit.key());
        String redisKey = PREFIX + key;

        Long count = redis.opsForValue().increment(redisKey);
        if (count != null && count == 1) {
            redis.expire(redisKey, rateLimit.window(), TimeUnit.SECONDS);
        }
        if (count != null && count > rateLimit.limit()) {
            log.warn("接口限流触发: key={}, count={}", key, count);
            throw new BaseException("请求过于频繁，请稍后再试", 4029);
        }
        return pjp.proceed();
    }

    private String resolveKey(String template) {
        String key = template;
        if (key.contains("{ip}")) {
            key = key.replace("{ip}", getClientIp());
        }
        if (key.contains("{userId}")) {
            Long userId = UserContext.getUserId();
            key = key.replace("{userId}", String.valueOf(userId));
        }
        return key;
    }

    private String getClientIp() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return "unknown";
        }
        HttpServletRequest request = attrs.getRequest();
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank() || "unknown".equalsIgnoreCase(ip)) {
            return request.getRemoteAddr();
        }
        if (ip.contains(",")) {
            return ip.split(",")[0].trim();
        }
        return ip;
    }
}
