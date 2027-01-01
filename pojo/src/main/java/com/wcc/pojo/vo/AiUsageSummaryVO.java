package com.wcc.pojo.vo;

import java.util.List;

/** 个人设置 · AI 用量与费用汇总视图（唯一口径为 ai_model_call JOIN ai_run，分币种且实际/估算分离）。 */
public record AiUsageSummaryVO(
        String range,
        String startDate,
        String endDate,
        String modelCode,
        boolean hasAnyHistory,
        long totalCalls,
        long totalInputTokens,
        long totalCacheReadTokens,
        long totalOutputTokens,
        long unknownCostCalls,
        List<CostLineVO> costTotals,
        List<ModelUsageVO> byModel,
        List<ModelOptionVO> modelOptions
) {
    public record CostLineVO(
            String currency,
            String costSource,
            String amount,
            long calls
    ) {
    }

    public record ModelUsageVO(
            String modelCode,
            String modelName,
            String providerCode,
            long calls,
            long inputTokens,
            long cacheReadTokens,
            long outputTokens,
            List<CostLineVO> costs,
            long unknownCostCalls,
            String billingStatus
    ) {
    }

    public record ModelOptionVO(
            String modelCode,
            String modelName,
            String providerCode,
            boolean configured
    ) {
    }
}
