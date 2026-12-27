package com.wcc.server.aspect;

import com.wcc.server.annotation.RateLimit;
import com.wcc.common.context.UserContext;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import com.wcc.server.utils.RedisUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;

/**
 * 接口限流切面（原子计数 + TTL，实现从首次请求开始的固定窗口）
 */
@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class RateLimitAspect {

    private final RedisUtils redis;

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint pjp, RateLimit rateLimit) throws Throwable {
        String key = resolveKey(rateLimit.key());
        long count = redis.increment(key, Duration.ofSeconds(rateLimit.window()));
        if (count > rateLimit.limit()) {
            log.warn("接口限流触发: key={}, count={}", key, count);
            throw new BaseException(ErrorCode.LIMIT_EXCEEDED, "请求过于频繁，请稍后再试");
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
        return com.wcc.server.utils.RedisKeys.requireValid(key);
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
