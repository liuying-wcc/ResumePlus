package com.wcc.pojo.dto;

/** 配置或更换供应商 API Key 请求参数（仅入库加密，绝不日志输出或回显）。 */
public record AiProviderKeyDTO(String apiKey) {
    @Override
    public String toString() {
        return "AiProviderKeyDTO[apiKey=***]";
    }
}
