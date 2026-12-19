package com.wcc.server.service;

import com.fasterxml.jackson.databind.JsonNode;

public interface AiConversationService {
    JsonNode query(String action, Long resumeId, Long id, String title, String model, Long before);
}
