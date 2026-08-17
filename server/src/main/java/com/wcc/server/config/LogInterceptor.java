package com.wcc.server.config;

import com.wcc.common.context.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 请求日志拦截器：记录每个接口的耗时、请求信息、统计请求次数。
 *
 * <p>统计指标可通过 /actuator 或自定义接口暴露（后续扩展）。</p>
 */
@Slf4j
@Component
public class LogInterceptor implements HandlerInterceptor {

    /** 全局请求计数器 */
    private static final AtomicLong requestCounter = new AtomicLong(0);

    /** 用于存放请求开始时间的 ThreadLocal */
    private static final ThreadLocal<Long> startTimeLocal = new ThreadLocal<>();
    private static final ThreadLocal<String> requestIdLocal = new ThreadLocal<>();

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request,
                             @NonNull HttpServletResponse response,
                             @NonNull Object handler) {
        // 1. 请求计数
        long requestId = requestCounter.incrementAndGet();
        requestIdLocal.set(String.valueOf(requestId));

        // 2. 记录开始时间
        startTimeLocal.set(System.currentTimeMillis());

        // 3. 获取用户信息（可能为 null，未登录请求）
        Long userId = UserContext.getUserId();

        // 4. 请求信息摘要
        log.info("[{}] → {} {} | IP: {} | User: {} | Params: {}",
                requestId,
                request.getMethod(),
                request.getRequestURI(),
                getClientIp(request),
                userId != null ? userId : "anonymous",
                sanitizeParams(request.getQueryString()));

        return true;
    }

    @Override
    public void postHandle(@NonNull HttpServletRequest request,
                           @NonNull HttpServletResponse response,
                           @NonNull Object handler,
                           ModelAndView modelAndView) {
        // 此方法在 Controller 执行后、视图渲染前调用。前后端分离项目通常不需要。
    }

    @Override
    public void afterCompletion(@NonNull HttpServletRequest request,
                                @NonNull HttpServletResponse response,
                                @NonNull Object handler,
                                Exception ex) {
        // 1. 计算耗时
        Long startTime = startTimeLocal.get();
        String requestId = requestIdLocal.get();
        long duration = startTime != null ? System.currentTimeMillis() - startTime : 0;

        // 2. 获取用户信息
        Long userId = UserContext.getUserId();

        // 3. 日志输出
        if (ex != null) {
            log.error("[{}] ← {} {} | Status: {} | {}ms | Error: {}",
                    requestId,
                    request.getMethod(),
                    request.getRequestURI(),
                    response.getStatus(),
                    duration,
                    ex.getMessage());
        } else {
            log.info("[{}] ← {} {} | Status: {} | {}ms | User: {}",
                    requestId,
                    request.getMethod(),
                    request.getRequestURI(),
                    response.getStatus(),
                    duration,
                    userId != null ? userId : "anonymous");
        }

        // 4. 清理 ThreadLocal
        startTimeLocal.remove();
        requestIdLocal.remove();
    }

    /**
     * 获取客户端真实 IP
     */
    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getHeader("WL-Proxy-Client-IP");
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            ip = request.getRemoteAddr();
        }
        // 多个代理时，取第一个真实 IP
        if (ip != null && ip.contains(",")) {
            ip = ip.split(",")[0].trim();
        }
        return ip;
    }

    /**
     * 脱敏查询参数（避免记录敏感信息）
     */
    private String sanitizeParams(String queryString) {
        if (queryString == null) return "";
        // 隐藏密码和 token 参数
        return queryString.replaceAll("(?i)(password|token|secret)=[^&]*", "$1=****");
    }

    /**
     * 获取当前请求计数（可暴露给监控接口）
     */
    public static long getRequestCount() {
        return requestCounter.get();
    }
}
