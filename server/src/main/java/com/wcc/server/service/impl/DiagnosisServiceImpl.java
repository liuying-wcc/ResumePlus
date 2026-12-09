package com.wcc.server.service.impl;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.Diagnosis;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.vo.DiagnosisVO;
import com.wcc.pojo.vo.PolishVO;
import com.wcc.server.repository.DiagnosisRepository;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.service.AiPolishService;
import com.wcc.server.service.DiagnosisService;
import com.wcc.server.service.PayOrderService;
import com.wcc.server.service.RuleScoreEngine;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DiagnosisServiceImpl implements DiagnosisService {

    private final com.wcc.server.service.ResumeContentService contentService;
    private final ResumeRepository resumeRepository;
    private final ResumeContentRepository resumeContentRepository;
    private final DiagnosisRepository diagnosisRepository;
    private final RuleScoreEngine scoreEngine;
    private final AiPolishService aiPolishService;
    private final PayOrderService payOrderService;

    /** 诊断结果缓存时长 */
    private static final long CACHE_HOURS = 24;

    @Override
    @Transactional
    public DiagnosisVO getOrCreateDiagnosis(Long resumeId, Long userId) {
        Resume resume = getOwnedResume(resumeId, userId);

        contentService.initialize(resumeId,userId);

        // 缓存：最新记录 24h 内直接返回
        Diagnosis latest = findLatest(resumeId);
        if (latest != null && latest.getCreateTime() != null
                && latest.getCreateTime().isAfter(LocalDateTime.now().minusHours(CACHE_HOURS))
                && (resume.getLastCompileTime()==null || !latest.getCreateTime().isBefore(resume.getLastCompileTime()))) {
            return toVO(latest);
        }

        // 组装模块数据 → 规则评分
        List<ResumeContent> contents = resumeContentRepository.lambdaQuery()
                .eq(ResumeContent::getResumeId, resumeId).eq(ResumeContent::getIsDeleted, 0)
                .list();
        Map<String, Object> modules = com.wcc.server.utils.ModuleDocuments.pack(contents);

        RuleScoreEngine.ScoreResult result = scoreEngine.score(com.wcc.server.utils.ModuleDocuments.scoring(modules), resume.getTargetJob());

        Diagnosis diagnosis = Diagnosis.builder()
                .resumeId(resumeId)
                .totalScore(result.getTotalScore())
                .dimensionScores(result.getDimensionScore())
                .advices(result.getAdvices())
                .aiPolishCount(latest == null ? 0 : latest.getAiPolishCount())
                .version(0)
                .createTime(LocalDateTime.now())
                .isDeleted((byte) 0)
                .build();
        diagnosisRepository.save(diagnosis);
        return toVO(diagnosis);
    }

    @Override
    @Transactional
    public PolishVO polish(Long resumeId, Long userId, String text) {
        getOwnedResume(resumeId, userId);

        // 权益校验 + 额度扣减：VIP 用户每次润色消耗 1 点 AI 额度
        com.wcc.pojo.vo.PrivilegeVO privilege = payOrderService.getMyPrivilege(userId);
        if (Boolean.TRUE.equals(privilege.getIsVip())) {
            payOrderService.consumeAiCredit(userId);
        }

        // 累加润色次数
        Diagnosis latest = findLatest(resumeId);
        if (latest != null) {
            latest.setAiPolishCount(latest.getAiPolishCount() + 1);
            diagnosisRepository.updateById(latest);
        }

        return aiPolishService.polish(text);
    }

    // ==================== 内部方法 ====================

    private Resume getOwnedResume(Long resumeId, Long userId) {
        Resume resume = resumeRepository.getById(resumeId);
        if (resume == null || !resume.getUserId().equals(userId)) {
            throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        }
        return resume;
    }

    private Diagnosis findLatest(Long resumeId) {
        return diagnosisRepository.lambdaQuery()
                .eq(Diagnosis::getResumeId, resumeId)
                .orderByDesc(Diagnosis::getCreateTime)
                .last("LIMIT 1")
                .one();
    }

    private DiagnosisVO toVO(Diagnosis d) {
        return DiagnosisVO.builder()
                .totalScore(d.getTotalScore())
                .dimensionScore(d.getDimensionScores())
                .advices(d.getAdvices())
                .createTime(d.getCreateTime())
                .build();
    }
}
