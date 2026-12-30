package com.wcc.server.utils;

/**
 * 项目 Redis 键的唯一入口（统一以 resumeplus: 开头）；占位符模板同时供限流注解使用。
 * 所有键均经过白名单正则校验，避免键空间污染。
 */
public final class RedisKeys {

    public static final String PREFIX = "resumeplus:";
    public static final String CAPTCHA_RATE = PREFIX + "rate:captcha:{ip}";
    public static final String LOGIN_RATE = PREFIX + "rate:login:{ip}";
    public static final String REFRESH_RATE = PREFIX + "rate:refresh:{ip}";
    public static final String REFRESH_TOKEN_PREFIX = PREFIX + "auth:refresh-token:";

    /** 业务读缓存键（统一 resumeplus:cache:*） */
    public static final String CACHE_TEMPLATES_LIST = PREFIX + "cache:templates:list";

    private static final java.util.regex.Pattern VALID = java.util.regex.Pattern.compile(
            PREFIX + "(?:auth:(?:captcha|revoked-token|refresh-token|user-sessions|refresh-grace):[A-Za-z0-9_-]+"
                    + "|rate:(?:captcha|login|refresh):[A-Za-z0-9._:%-]+"
                    + "|cache:(?:enum:[a-z-]+|templates:list|template:[0-9]+)"
                    + "|lock:cache:[A-Za-z0-9_-]+)");

    private RedisKeys() {}

    /** String：验证码答案。 */
    public static String captcha(String captchaKey) {
        return PREFIX + "auth:captcha:" + captchaKey;
    }

    /** String：已撤销 Token 的标记。 */
    public static String revokedToken(String tokenId) {
        return PREFIX + "auth:revoked-token:" + tokenId;
    }

    /** String：Refresh Token 所属用户 ID。 */
    public static String refreshToken(String refreshTokenId) {
        return REFRESH_TOKEN_PREFIX + refreshTokenId;
    }

    /** Set：用户各登录会话的有效 Refresh Token ID。 */
    public static String userSessions(Long userId) {
        return PREFIX + "auth:user-sessions:" + userId;
    }

    /** String（JSON 对象）：旧 Refresh Token 的幂等轮换结果。 */
    public static String refreshGrace(String oldRefreshTokenId) {
        return PREFIX + "auth:refresh-grace:" + oldRefreshTokenId;
    }

    /** String（JSON）：按类型独立缓存的后端枚举列表（如 resumeplus:cache:enum:job-status）。 */
    public static String cacheEnum(String enumType) {
        return PREFIX + "cache:enum:" + enumType;
    }

    /** String（JSON）：单个简历模板详情缓存。 */
    public static String cacheTemplate(Long templateId) {
        return PREFIX + "cache:template:" + templateId;
    }

    /** String（UUID 锁令牌）：缓存重建互斥分布式锁（防缓存击穿）。 */
    public static String cacheLock(String lockName) {
        return PREFIX + "lock:cache:" + lockName;
    }

    public static String requireValid(String key) {
        if (key == null || !VALID.matcher(key).matches()) {
            throw new IllegalArgumentException("非法 Redis 键: " + key);
        }
        return key;
    }
}
