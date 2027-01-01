package com.wcc.pojo.dto;

/** 新增或编辑模型请求参数（公开定价统一由 model_pricing.yaml 维护）。 */
public record AiModelSaveDTO(String modelName, String modelId, Integer contextLimit, Integer maxOutputTokens) {
}
