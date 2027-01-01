package com.wcc.pojo.vo;

import java.util.List;

/** 内部接口专用：供 Python AI 服务实时加载启用模型与解密密钥（仅 AI_INTERNAL 可见）。 */
public record AiRuntimeModelsVO(
        String defaultModelCode,
        List<RuntimeModel> models
) {
    public record RuntimeModel(
            String modelCode,
            String modelName,
            String modelId,
            String providerCode,
            boolean builtinProvider,
            String protocol,
            String baseUrl,
            String apiKey,
            int contextLimit,
            int maxOutputTokens,
            boolean isDefault
    ) {
        @Override
        public String toString() {
            return "RuntimeModel[modelCode=" + modelCode + ", providerCode=" + providerCode + "]";
        }
    }
}
