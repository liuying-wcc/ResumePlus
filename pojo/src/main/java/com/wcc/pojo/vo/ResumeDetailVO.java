package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 简历详情 VO（元信息 + 内容模块列表）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResumeDetailVO {

    private Long id;

    private Long userId;

    /** 简历名称 */
    private String title;

    /** 语言 */
    private String language;

    /** 最后编辑时间 */
    private LocalDateTime lastCompileTime;

    /** 目标职位 */
    private String targetJob;

    /** 行业分类 */
    private String industry;

    /** 最高学历 */
    private String highestEdu;

    /** 毕业院校 */
    private String collegeName;

    /** 工作年限 */
    private Integer workYears;

    /** 当前职位名称 */
    private String currentTitle;

    /** 模板 ID */
    private Long templateId;

    /** 模板名称 */
    private String templateName;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    /** 内容模块列表（按 sortOrder 升序） */
    private List<ContentVO> content;
}
