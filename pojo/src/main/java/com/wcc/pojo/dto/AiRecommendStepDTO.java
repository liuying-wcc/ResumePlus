package com.wcc.pojo.dto;

import java.util.List;
import java.util.Map;

/**
 * 新建简历「AI 分步推荐」单步生成请求体。
 */
public record AiRecommendStepDTO(
        Long resumeId,
        String moduleType,
        String modelCode,
        List<ConfirmedModule> confirmedModules) {

    /** 前序已由用户确认的模块滚动上下文 */
    public record ConfirmedModule(
            String moduleType,
            Map<String, Object> data) {}
}
