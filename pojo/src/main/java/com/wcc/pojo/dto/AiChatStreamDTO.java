package com.wcc.pojo.dto;

public record AiChatStreamDTO(
        String requestId,
        String clientMessageId,
        String userId,
        String resumeId,
        String conversationId,
        String modelCode,
        String text,
        java.util.List<AiReference> references) {}
