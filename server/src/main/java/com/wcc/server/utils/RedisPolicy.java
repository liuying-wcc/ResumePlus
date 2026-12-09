package com.wcc.server.utils;

import java.time.Duration;

/** 固定业务策略；Token 会话和撤销记录的 TTL 必须按 Token 实际剩余时间计算。 */
public final class RedisPolicy {

    public static final Duration CAPTCHA_TTL = Duration.ofMinutes(5);
    public static final Duration REFRESH_GRACE_TTL = Duration.ofSeconds(30);
    public static final Duration UNREAD_TTL = Duration.ofDays(30);
    public static final Duration DAILY_VIEW_TTL = Duration.ofDays(1);
    public static final int RATE_WINDOW_SECONDS = 60;
    public static final int CAPTCHA_LIMIT = 20;
    public static final int LOGIN_LIMIT = 5;
    public static final int REGISTER_LIMIT = 5;
    public static final int REFRESH_LIMIT = 10;

    private RedisPolicy() {}
}
