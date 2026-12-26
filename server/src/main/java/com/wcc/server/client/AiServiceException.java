package com.wcc.server.client;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;

/** Python 错误码供 HTTP 和 SSE 共用，展示文案由本地确定。 */
public final class AiServiceException extends BaseException {
    private final String aiCode;

    private AiServiceException(ErrorCode error, String aiCode, String message) {
        super(error, message);
        this.aiCode = aiCode;
    }

    public String getAiCode() {
        return aiCode;
    }

    static AiServiceException from(int status, String code) {
        ErrorCode error = switch (status) {
            case 400 -> ErrorCode.INVALID_ARGUMENT;
            case 403 -> ErrorCode.FORBIDDEN;
            case 404 -> ErrorCode.NOT_FOUND;
            case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
            case 409 -> ErrorCode.CONFLICT;
            case 410 -> ErrorCode.AI_EXPIRED;
            case 413 -> ErrorCode.PAYLOAD_TOO_LARGE;
            case 415 -> ErrorCode.UNSUPPORTED_MEDIA;
            case 422 -> ErrorCode.AI_INVALID_ARGUMENT;
            case 429 -> ErrorCode.LIMIT_EXCEEDED;
            case 500 -> ErrorCode.SYSTEM_ERROR;
            case 502 -> ErrorCode.AI_BAD_GATEWAY;
            case 504 -> ErrorCode.AI_TIMEOUT;
            default -> ErrorCode.SERVICE_UNAVAILABLE;
        };
        if (!code.matches("[A-Z][A-Z0-9_]{0,63}")) {
            code = error.name();
        }
        String message = switch (code) {
            case "BUSY" -> "已有回答正在生成";
            case "ID_CONFLICT" -> "请使用新的消息标识";
            case "CANCELLED" -> "执行已停止";
            case "CONTEXT_LIMIT" -> "上下文过长，请缩短输入或新建会话";
            case "MODEL_RATE_LIMIT" -> "模型请求过于频繁，请稍后再试";
            case "MODEL_DISABLED" -> "模型未启用";
            case "FORBIDDEN" -> "AI 服务访问受限";
            default -> error.getMessage();
        };
        return new AiServiceException(error, code, message);
    }
}
