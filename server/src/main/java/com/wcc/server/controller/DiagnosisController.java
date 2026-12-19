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
     * TODO：接入真实 AI 诊断及岗位分析；当前结果来自 RuleScoreEngine 离线规则。
     * 实现时清理该引擎中的临时评分规则、固定技能词库和建议文案，并处理旧规则诊断缓存，
     * 避免旧结果继续作为 AI 报告返回；同步替换前端的固定评分评语和空建议推断。
     */
    @PostMapping("/{id}/score")
    public Result<DiagnosisVO> score(@PathVariable Long id) {
        DiagnosisVO vo = diagnosisService.getOrCreateDiagnosis(id, UserContext.getUserId());
        log.info("AI 评分: resumeId={}", id);
        return Result.ok(vo);
    }

    /**
     * AI 润色（离线规则模板）
     * TODO：接入真实 AI 文本润色；当前由 AiPolishServiceImpl 拼接前缀和返回固定建议。
     * 实现时删除该类中的“主导”前缀、固定建议及配套临时判断，保持鉴权，
     * 同步前端结果展示；不得把旧规则输出当作真实 AI 结果兜底。
     */
    @PostMapping("/{id}/polish")
    public Result<PolishVO> polish(@PathVariable Long id, @RequestBody PolishDTO dto) {
        return Result.ok(diagnosisService.polish(id, UserContext.getUserId(), dto.getText()));
    }
}
