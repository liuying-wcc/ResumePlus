package com.wcc.server.controller;

import com.wcc.common.result.Result;
import com.wcc.pojo.vo.AiRuntimeModelsVO;
import com.wcc.server.service.AiSettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 内部专用接口：供 Python AI 服务按需加载本机启用的模型与解密密钥（仅 AI_INTERNAL 权限可访问）。 */
@RestController
@RequestMapping("/internal/ai/models")
@RequiredArgsConstructor
public class InternalAiModelController {

    private final AiSettingsService settingsService;

    @GetMapping("/runtime")
    public Result<AiRuntimeModelsVO> runtime(@RequestParam(required = false) Long userId) {
        return Result.ok(settingsService.runtimeModels(userId));
    }
}
