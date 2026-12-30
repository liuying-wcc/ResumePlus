package com.wcc.server.utils;

import java.time.Duration;

/** 固定业务策略；Token 会话和撤销记录的 TTL 必须按 Token 实际剩余时间计算。 */
public final class RedisPolicy {

    /** 认证与限流策略 */
    public static final Duration CAPTCHA_TTL = Duration.ofMinutes(5);
    public static final Duration REFRESH_GRACE_TTL = Duration.ofSeconds(30);
    public static final int RATE_WINDOW_SECONDS = 60;
    public static final int CAPTCHA_LIMIT = 20;
    public static final int LOGIN_LIMIT = 5;
    public static final int REFRESH_LIMIT = 10;

    /** 业务读缓存策略（含防穿透空值短 TTL 与防击穿互斥锁参数） */
    public static final Duration CACHE_ENUMS_TTL = Duration.ofHours(24);
    public static final Duration CACHE_TEMPLATES_TTL = Duration.ofMinutes(30);
    public static final Duration CACHE_NULL_TTL = Duration.ofMinutes(2);
    public static final Duration CACHE_LOCK_TTL = Duration.ofSeconds(10);
    public static final long CACHE_LOCK_WAIT_MS = 40L;
    public static final int CACHE_LOCK_MAX_RETRIES = 35;

    private RedisPolicy() {}
}
