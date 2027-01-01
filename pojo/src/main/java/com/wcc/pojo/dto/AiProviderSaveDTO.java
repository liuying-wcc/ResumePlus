package com.wcc.pojo.dto;

/** 新增或编辑模型供应商请求参数（协议统一为 openai_chat）。 */
public record AiProviderSaveDTO(String name, String baseUrl) {
}
