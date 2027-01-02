package com.wcc.pojo.dto;

import java.util.List;
import java.util.Map;

/**
 * Java 组装后转发 Python AI 服务的分步推荐内部载荷（已剥离岗位 notes 与基础简历 info / source_detail）。
 */
public record AiRecommendInternalDTO(
        String requestId,
        String userId,
        String resumeId,
        String modelCode,
        String moduleType,
        AiJobContextDTO job,
        List<Map<String, Object>> materials,
        List<AiRecommendStepDTO.ConfirmedModule> confirmedModules) {}
