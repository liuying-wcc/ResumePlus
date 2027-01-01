package com.wcc.pojo.vo;

import java.time.LocalDateTime;

/** 单模型连接测试结果视图（不写入 ai_run / ai_model_call）。 */
public record AiModelTestVO(
        Long modelId,
        boolean ok,
        String status,
        Long latencyMs,
        String errorCode,
        String errorMessage,
        LocalDateTime testedAt
) {
}
