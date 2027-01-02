package com.wcc.pojo.dto;

import java.util.Map;

public record AiChatStreamDTO(
        String requestId,
        String clientMessageId,
        String userId,
        String resumeId,
        String conversationId,
        String modelCode,
        String text,
        java.util.List<AiReference> references,
        boolean allowReadProfile,
        AiJobContextDTO job,
        Map<String, String> basicIntent) {}
