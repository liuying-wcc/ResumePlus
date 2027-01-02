package com.wcc.pojo.dto;

public record AiChatSendDTO(
        Long resumeId,
        Long conversationId,
        String clientMessageId,
        String modelCode,
        String text,
        java.util.List<AiReference> references,
        Boolean allowReadProfile) {}
