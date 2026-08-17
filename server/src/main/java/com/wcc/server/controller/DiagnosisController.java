package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.PolishDTO;
import com.wcc.pojo.vo.DiagnosisVO;
import com.wcc.pojo.vo.PolishVO;
import com.wcc.server.service.DiagnosisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 诊断接口（需 ROLE_APPLICANT）
 */
@RestController
@RequestMapping("/applicant/diagnosis")
@RequiredArgsConstructor
@Slf4j
public class DiagnosisController {

    private final DiagnosisService diagnosisService;

    /**
     * 简历评分（同简历 24h 缓存）
     */
    @PostMapping("/{id}/score")
    public Result<DiagnosisVO> score(@PathVariable Long id) {
        DiagnosisVO vo = diagnosisService.getOrCreateDiagnosis(id, UserContext.getUserId());
        log.info("AI 评分: resumeId={}", id);
        return Result.ok(vo);
    }

    /**
     * AI 润色（离线规则模板）
     */
    @PostMapping("/{id}/polish")
    public Result<PolishVO> polish(@PathVariable Long id, @RequestBody PolishDTO dto) {
        return Result.ok(diagnosisService.polish(id, UserContext.getUserId(), dto.getText()));
    }
}
