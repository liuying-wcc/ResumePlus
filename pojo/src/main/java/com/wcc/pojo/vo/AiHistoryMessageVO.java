package com.wcc.pojo.vo;

public record AiHistoryMessageVO(
        String id, String requestId, String role, String text, String name, String status, String error,
        java.util.List<String> references, String provider, String finishReason, AiMessageUsageVO usage, AiMessageCostVO cost, Long elapsedMs, Long durationMs,
        String thinkingContent, Long thinkingDurationMs,
        java.util.List<ToolSummary> tools, java.util.List<ModelCall> modelCalls) {

    public record ToolSummary(String toolCallId, Integer callNo, Integer order, String title,
                              String status, Integer sections, Long durationMs, String reason) {}

    public record ModelCall(Integer callNo, String status, Integer thinkingLength, Integer textLength,
                            Long thinkingDurationMs, java.util.Map<String, Long> usage, AiMessageCostVO cost) {}
}
