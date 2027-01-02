package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.AiChatStopDTO;
import com.wcc.pojo.dto.AiRecommendStepDTO;
import com.wcc.pojo.vo.AiChatStopVO;
import com.wcc.server.service.AiRecommendService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 新建简历「AI 分步推荐」单步生成与中断控制器。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/applicant/ai/recommend")
public class AiRecommendController {

    private final AiRecommendService service;

    @PostMapping(value = "/step", produces = "text/event-stream")
    public SseEmitter step(@RequestBody AiRecommendStepDTO dto, HttpServletResponse response) {
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-cache");
        return service.step(UserContext.getUserId(), dto);
    }

    @PostMapping("/stop")
    public Result<AiChatStopVO> stop(@RequestBody AiChatStopDTO dto) {
        return Result.ok(service.stop(UserContext.getUserId(), dto));
    }
}
