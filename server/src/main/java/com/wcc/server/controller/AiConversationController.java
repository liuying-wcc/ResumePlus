package com.wcc.server.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.wcc.pojo.vo.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.AiConversationUpdateDTO;
import com.wcc.server.service.AiConversationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/applicant/ai/conversations")
public class AiConversationController {
    private final AiConversationService service;
    private final ObjectMapper json;

    @GetMapping("")
    public Result<AiConversationListVO> list(@RequestParam Long resumeId) {
        return Result.ok(json.convertValue(service.query("list", resumeId, null,null,null,null), AiConversationListVO.class));
    }

    @GetMapping("/{id}")
    public Result<AiConversationDetailVO> detail(@RequestParam Long resumeId, @PathVariable Long id, @RequestParam(required=false) String modelCode) {
        return Result.ok(json.convertValue(service.query("detail", resumeId, id,null,modelCode,null), AiConversationDetailVO.class));
    }

    @GetMapping("/{id}/messages")
    public Result<AiHistoryPageVO> messages(@RequestParam Long resumeId, @PathVariable Long id, @RequestParam(required=false) Long before) {
        return Result.ok(json.convertValue(service.query("messages", resumeId, id,null,null,before), AiHistoryPageVO.class));
    }

    @PostMapping("/{id}/touch")
    public Result<JsonNode> touch(@RequestParam Long resumeId, @PathVariable Long id) {
        return Result.ok(service.query("touch", resumeId, id,null,null,null));
    }

    @PatchMapping("/{id}")
    public Result<JsonNode> rename(@RequestParam Long resumeId, @PathVariable Long id, @RequestBody AiConversationUpdateDTO body) {
        return Result.ok(service.query("rename", resumeId, id,body.title(),null,null));
    }

    @DeleteMapping("/{id}")
    public Result<JsonNode> delete(@RequestParam Long resumeId, @PathVariable Long id) {
        return Result.ok(service.query("delete", resumeId, id,null,null,null));
    }
}
