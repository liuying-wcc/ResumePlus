package com.wcc.pojo.dto;

public record AiHistoryQueryDTO(String action, String userId, String resumeId, String id,
                                String title, String modelCode, String before, java.util.List<Long> conversationIds) {}
