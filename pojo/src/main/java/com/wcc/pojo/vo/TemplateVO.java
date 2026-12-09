package com.wcc.pojo.vo;

import com.wcc.pojo.config.ResumeStyleConfig;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 模板列表返回 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TemplateVO {

    private Long id;

    /** 模板名称 */
    private String name;

    /** 缩略图 URL */
    private String thumbnail;

    /** 分类（简约/商务/校园...） */
    private String category;

    /** 是否付费模板 */
    private Boolean isPremium;

    /** 用于模板选择、预览和适用方向展示，内容不含用户数据。 */
    private ResumeStyleConfig configJson;
}
