package com.wcc.server.utils;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** 项目 Redis 键的唯一入口；占位符模板同时供限流注解使用。 */
public final class RedisKeys {

    public static final String PREFIX = "resumeplus:";
    public static final String CAPTCHA_RATE = PREFIX + "rate:captcha:{ip}";
    public static final String LOGIN_RATE = PREFIX + "rate:login:{ip}";
    public static final String REGISTER_RATE = PREFIX + "rate:register:{ip}";
    public static final String REFRESH_RATE = PREFIX + "rate:refresh:{ip}";
    public static final String REFRESH_TOKEN_PREFIX = PREFIX + "auth:refresh-token:";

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

    /** String（JSON 整数）：消息未读数。 */
    public static String unreadCount(Long userId) {
        return PREFIX + "msg:unread:" + userId;
    }

    /** String（JSON 整数）：招聘者当日简历查看次数。 */
    public static String dailyResumeView(Long userId, LocalDate date) {
        return PREFIX + "application:daily-view:" + userId + ":"
                + date.format(DateTimeFormatter.BASIC_ISO_DATE);
    }
}
