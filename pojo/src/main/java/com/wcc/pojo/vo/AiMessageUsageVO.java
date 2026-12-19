package com.wcc.pojo.vo;

public record AiMessageUsageVO(
        Long inputTokens, Long outputTokens, Long totalTokens,
        Long cacheReadTokens, Long cacheWriteTokens, Long reasoningTokens) {}
