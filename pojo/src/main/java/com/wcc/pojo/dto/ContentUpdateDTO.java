package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 新增/更新正式简历内容模块请求体（路线 B 九大标准模块 + CUSTOM）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContentUpdateDTO {

    /** 模块类型编码（对应 ModuleTypeEnum：1 BASIC, 2 WORK, 3 EDU, 4 PROJECT, 5 SKILL, 6 CUSTOM, 8 HONORS, 9 SUMMARY, 10 INTERN, 11 OPENSOURCE） */
    private Integer moduleType;

    /** 模块内容 JSON（按路线 B 模块结构校验） */
    private Map<String, Object> moduleData;

    /** 乐观锁版本基线（更新单模块时传 resume_content.version，新增模块时传 resume.version） */
    private Long version;
}
