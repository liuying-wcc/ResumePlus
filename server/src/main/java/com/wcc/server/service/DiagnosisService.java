package com.wcc.server.service;

import com.wcc.pojo.vo.DiagnosisVO;
import com.wcc.pojo.vo.PolishVO;

public interface DiagnosisService {

    /**
     * 获取/生成诊断结果（同简历 24h 内命中缓存，不重复计算）
     */
    DiagnosisVO getOrCreateDiagnosis(Long resumeId, Long userId);

    /**
     * AI 润色（规则模板改写），并累加该简历的润色次数
     */
    PolishVO polish(Long resumeId, Long userId, String text);
}
