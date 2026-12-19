package com.wcc.pojo.vo;

public record AiConversationVO(String id, String title, String modelCode, String requestId, boolean running, String lastUsedAt, int pendingVersions) {}
