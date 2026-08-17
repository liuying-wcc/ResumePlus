package com.wcc.pojo.dto;

import com.wcc.pojo.config.ResumeStyleConfig;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 模板管理请求体（管理员）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TemplateDTO {

    /** 模板名称 */
    private String name;

    /** 缩略图 URL */
    private String thumbnail;

    /** 分类 */
    private String category;

    /** 样式配置（CSS 变量） */
    private ResumeStyleConfig configJson;

    /** 是否付费模板 */
    private Boolean isPremium;
}
