package com.wcc.pojo.vo;

import java.time.LocalDateTime;
import java.util.List;

/** 个人设置 · AI 模型配置总览视图（绝不包含明文或密文 API Key）。 */
public record AiSettingsVO(
        String defaultModelCode,
        String defaultModelName,
        boolean cryptoConfigured,
        boolean aiServiceReachable,
        List<ProviderVO> providers
) {
    public record ProviderVO(
            Long id,
            String providerCode,
            String name,
            boolean builtin,
            String protocol,
            String baseUrl,
            String keySource,
            boolean keyConfigured,
            boolean hasDbKey,
            boolean hasEnvKey,
            int sortOrder,
            List<ModelVO> models
    ) {
    }

    public record ModelVO(
            Long id,
            Long providerId,
            String providerCode,
            String modelCode,
            String modelName,
            String modelId,
            boolean builtin,
            int contextLimit,
            int maxOutputTokens,
            boolean enabled,
            boolean isDefault,
            String lastTestStatus,
            LocalDateTime lastTestedAt,
            String lastTestError,
            int sortOrder
    ) {
    }
}
