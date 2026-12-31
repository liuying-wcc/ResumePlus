package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 简历列表项 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResumeListVO {

    private Long id;
    private Long jobId;

    /** 简历名称 */
    private String title;

    /** 使用的模板 ID */
    private Long templateId;

    /** 模板名称 */
    private String templateName;

    /** 目标职位 */
    private String targetJob;

    /** 语言 */
    private String language;

    /** 最后编辑时间 */
    private LocalDateTime lastCompileTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    /** 是否置顶（0=否, 1=是） */
    private byte isTop;
}
