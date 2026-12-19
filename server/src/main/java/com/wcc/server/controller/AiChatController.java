package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.*;
import com.wcc.pojo.vo.*;
import com.wcc.server.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/applicant/ai/chat")
public class AiChatController {
    private final AiChatService service;

    @PostMapping(value="/stream", produces="text/event-stream")
    public org.springframework.web.servlet.mvc.method.annotation.SseEmitter stream(
            @RequestBody AiChatSendDTO dto, jakarta.servlet.http.HttpServletResponse response) {
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-cache");
        return service.stream(UserContext.getUserId(), dto);
    }

    @GetMapping(value="/{requestId}/stream", produces="text/event-stream")
    public SseEmitter resume(@PathVariable String requestId, @RequestParam Long resumeId,
                             @RequestParam Long conversationId, @RequestParam(defaultValue="0") int offset,
                             @RequestParam(defaultValue="0") int thinkingOffset,
                             jakarta.servlet.http.HttpServletResponse response) {
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-store");
        return service.resume(UserContext.getUserId(), requestId, resumeId, conversationId, offset, thinkingOffset);
    }

    @PostMapping("/stop")
    public Result<AiChatStopVO> stop(@RequestBody AiChatStopDTO dto) {
        return Result.ok(service.stop(UserContext.getUserId(), dto));
    }
}
