package com.wcc.pojo.dto;

public record AiChatSendDTO(
        Long resumeId,
        Long conversationId,
        String clientMessageId,
        String modelCode,
        String text, Long versionId, String baseHash) {}
