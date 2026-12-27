package com.wcc.server.utils;

/** 项目 Redis 键的唯一入口；占位符模板同时供限流注解使用。 */
public final class RedisKeys {

    public static final String PREFIX = "resumeplus:";
    public static final String CAPTCHA_RATE = PREFIX + "rate:captcha:{ip}";
    public static final String LOGIN_RATE = PREFIX + "rate:login:{ip}";
    public static final String REFRESH_RATE = PREFIX + "rate:refresh:{ip}";
    public static final String REFRESH_TOKEN_PREFIX = PREFIX + "auth:refresh-token:";

    private static final java.util.regex.Pattern VALID = java.util.regex.Pattern.compile(
            PREFIX + "(?:auth:(?:captcha|revoked-token|refresh-token|user-sessions|refresh-grace):[A-Za-z0-9_-]+"
                    + "|rate:(?:captcha|login|refresh):[A-Za-z0-9._:%-]+)");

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

    public static String requireValid(String key) {
        if (key == null || !VALID.matcher(key).matches()) {
            throw new IllegalArgumentException("非法 Redis 键");
        }
        return key;
    }
}
