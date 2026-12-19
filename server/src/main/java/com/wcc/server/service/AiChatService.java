package com.wcc.server.service;

import com.wcc.pojo.dto.*;
import com.wcc.pojo.vo.*;

public interface AiChatService {
    org.springframework.web.servlet.mvc.method.annotation.SseEmitter stream(Long userId, AiChatSendDTO dto);
    org.springframework.web.servlet.mvc.method.annotation.SseEmitter resume(Long uid, String requestId, Long resumeId, Long conversationId, int offset, int thinkingOffset);
    AiChatStopVO stop(Long userId, AiChatStopDTO dto);
}
