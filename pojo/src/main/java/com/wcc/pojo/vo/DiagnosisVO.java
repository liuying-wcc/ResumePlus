package com.wcc.pojo.vo;

import com.wcc.pojo.config.AdvicesConfig;
import com.wcc.pojo.config.DimensionScoreConfig;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 诊断结果 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiagnosisVO {

    /** 综合评分（0-100） */
    private Integer totalScore;

    /** 各维度评分 */
    private DimensionScoreConfig dimensionScore;

    /** 建议列表 */
    private AdvicesConfig advices;

    private LocalDateTime createTime;
}
