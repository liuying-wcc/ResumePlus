package com.wcc.pojo.vo;

import com.wcc.pojo.config.ResumeStyleConfig;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 公开分享数据 VO（只包含渲染所需数据，不泄露敏感字段）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShareDataVO {

    /** 简历名称 */
    private String title;

    /** 模块内容，schemaVersion=2，content 为有序独立模块列表 */
    private Map<String, Object> modules;

    /** 模板样式配置（换肤） */
    private ResumeStyleConfig templateConfig;
}
