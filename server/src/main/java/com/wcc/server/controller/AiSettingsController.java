package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.AiModelEnabledDTO;
import com.wcc.pojo.dto.AiModelSaveDTO;
import com.wcc.pojo.dto.AiProviderKeyDTO;
import com.wcc.pojo.dto.AiProviderSaveDTO;
import com.wcc.pojo.vo.AiModelTestVO;
import com.wcc.pojo.vo.AiSettingsVO;
import com.wcc.pojo.vo.AiUsageSummaryVO;
import com.wcc.server.service.AiSettingsService;
import com.wcc.server.service.AiUsageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 个人设置 · AI 模型配置与 AI 用量统计接口（本机所有者专属）。 */
@RestController
@RequestMapping("/applicant/settings/ai")
@RequiredArgsConstructor
public class AiSettingsController {

    private final AiSettingsService settingsService;
    private final AiUsageService usageService;

    @GetMapping("/providers")
    public Result<AiSettingsVO> getSettings() {
        return Result.ok(settingsService.getSettings(UserContext.getUserId()));
    }

    @PostMapping("/providers")
    public Result<Long> createProvider(@RequestBody AiProviderSaveDTO dto) {
        return Result.ok(settingsService.createProvider(UserContext.getUserId(), dto));
    }

    @PutMapping("/providers/{id}")
    public Result<Void> updateProvider(@PathVariable Long id, @RequestBody AiProviderSaveDTO dto) {
        settingsService.updateProvider(UserContext.getUserId(), id, dto);
        return Result.ok(null);
    }

    @DeleteMapping("/providers/{id}")
    public Result<Void> deleteProvider(@PathVariable Long id) {
        settingsService.deleteProvider(UserContext.getUserId(), id);
        return Result.ok(null);
    }

    @PutMapping("/providers/{id}/api-key")
    public Result<Void> updateApiKey(@PathVariable Long id, @RequestBody AiProviderKeyDTO dto) {
        settingsService.updateApiKey(UserContext.getUserId(), id, dto);
        return Result.ok(null);
    }

    @DeleteMapping("/providers/{id}/api-key")
    public Result<Void> clearApiKey(@PathVariable Long id) {
        settingsService.clearApiKey(UserContext.getUserId(), id);
        return Result.ok(null);
    }

    @PostMapping("/providers/{providerId}/models")
    public Result<Long> createModel(@PathVariable Long providerId, @RequestBody AiModelSaveDTO dto) {
        return Result.ok(settingsService.createModel(UserContext.getUserId(), providerId, dto));
    }

    @PutMapping("/models/{id}")
    public Result<Void> updateModel(@PathVariable Long id, @RequestBody AiModelSaveDTO dto) {
        settingsService.updateModel(UserContext.getUserId(), id, dto);
        return Result.ok(null);
    }

    @DeleteMapping("/models/{id}")
    public Result<Void> deleteModel(@PathVariable Long id) {
        settingsService.deleteModel(UserContext.getUserId(), id);
        return Result.ok(null);
    }

    @PutMapping("/models/{id}/enabled")
    public Result<Void> toggleModelEnabled(@PathVariable Long id, @RequestBody AiModelEnabledDTO dto) {
        if (dto == null || dto.enabled() == null) {
            throw new com.wcc.common.exception.BaseException(
                    com.wcc.common.result.ErrorCode.INVALID_ARGUMENT, "缺少启用状态参数");
        }
        settingsService.toggleModelEnabled(UserContext.getUserId(), id, dto.enabled());
        return Result.ok(null);
    }

    @PutMapping("/models/{id}/default")
    public Result<Void> setDefaultModel(@PathVariable Long id) {
        settingsService.setDefaultModel(UserContext.getUserId(), id);
        return Result.ok(null);
    }

    @PostMapping("/models/{id}/test")
    public Result<AiModelTestVO> testModel(@PathVariable Long id) {
        return Result.ok(settingsService.testModel(UserContext.getUserId(), id));
    }

    @GetMapping("/usage")
    public Result<AiUsageSummaryVO> getUsage(
            @RequestParam(defaultValue = "7d") String range,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate,
            @RequestParam(required = false) String modelCode
    ) {
        return Result.ok(usageService.summarize(UserContext.getUserId(), range, startDate, endDate, modelCode));
    }
}
