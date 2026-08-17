package com.wcc.pojo.vo;

import com.wcc.pojo.config.ResumeStyleConfig;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 模板详情 VO（含 configJson，编辑器切模板用）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TemplateDetailVO {

    private Long id;

    private String name;

    private String thumbnail;

    private String category;

    private Boolean isPremium;

    /** 模板样式配置（CSS 变量） */
    private ResumeStyleConfig configJson;
}
