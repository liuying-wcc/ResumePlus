package com.wcc.server.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口限流注解（Redis 计数器固定窗口）
 * <p>
 * key 支持占位符：{ip} 客户端 IP、{userId} 当前登录用户。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /** 限流 key（由 RedisKeys 提供，如 LOGIN_RATE） */
    String key();

    /** 窗口内最大请求次数 */
    int limit() default 10;

    /** 窗口时长（秒） */
    int window() default 60;
}
