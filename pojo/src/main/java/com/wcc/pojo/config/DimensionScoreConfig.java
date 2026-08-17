package com.wcc.pojo.config;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 简历多维度评分（对应 diagnosis.dimension_scores）
 * <p>
 * 维度：完整度25% + 专业度20% + 量化度25% + 相关性15% + 排版15%
 */
@Data
public class DimensionScoreConfig implements Serializable {

    /** 各维度评分 */
    private List<Dimension> dimensions = new ArrayList<>();

    @Data
    public static class Dimension implements Serializable {
        /** 维度标识（completeness / professionalism / quantification / relevance / typography） */
        private String code;
        /** 维度名称 */
        private String label;
        /** 0-100 分 */
        private Integer score;
        /** 权重（25/20/25/15/15） */
        private Integer weight;
        /** 得分明细/依据 */
        private List<String> details = new ArrayList<>();
    }
}
