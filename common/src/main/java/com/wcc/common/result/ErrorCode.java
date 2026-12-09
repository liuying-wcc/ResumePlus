package com.wcc.common.result;

import lombok.Getter;

/** 业务码是稳定合同；HTTP 状态由目录集中映射，不按文案推断。 */
@Getter
public enum ErrorCode {
    INVALID_ARGUMENT(4001, 400, "请求参数不正确"),
    METHOD_NOT_ALLOWED(405, 405, "请求方法不支持"),
    UNSUPPORTED_MEDIA(415, 415, "请求内容类型不支持"),
    PAYLOAD_TOO_LARGE(413, 413, "上传文件过大"),
    UNAUTHENTICATED(401, 401, "未登录或登录已过期"),
    INVALID_CREDENTIALS(4101, 401, "用户名或密码错误"),
    FORBIDDEN(403, 403, "权限不足"),
    SHARE_PASSWORD(4010, 403, "分享访问密码不正确"),
    NOT_FOUND(404, 404, "资源不存在"),
    USER_NOT_FOUND(4020, 404, "用户不存在"),
    SHARE_EXPIRED(4011, 404, "分享链接已过期"),
    CONFLICT(4090, 409, "数据状态已变化，请刷新后重试"),
    ALREADY_APPLIED(4091, 409, "您已投递过该职位"),
    ALREADY_PAID(4092, 409, "订单已支付，请勿重复支付"),
    DUPLICATE_NAME(4093, 409, "名称已存在"),
    AI_CREDITS_EXHAUSTED(4031, 403, "AI 额度已用完，请升级会员"),
    JOB_CAPACITY_EXCEEDED(4094, 409, "职位数量已达套餐容量上限"),
    LIMIT_EXCEEDED(4029, 429, "请求频率或每日次数已达上限"),
    SERVICE_UNAVAILABLE(503, 503, "服务暂不可用，请稍后重试"),
    SYSTEM_ERROR(500, 500, "系统繁忙，请稍后重试");

    private final int code;
    private final int httpStatus;
    private final String message;

    ErrorCode(int code, int httpStatus, String message) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.message = message;
    }

}
