package com.wcc.pojo.vo;

import java.util.Map;

public record AiConversationDetailVO(AiContextUsageVO usage, CostSummary costSummary) {
    public record CostSummary(Map<String, String> totals, long unknown) {}
}
