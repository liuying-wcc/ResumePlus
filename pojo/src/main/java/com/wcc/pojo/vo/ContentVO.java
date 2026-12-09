package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 简历内容模块 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContentVO {

    /** 模块类型（1:BASIC, 2:WORK, 3:EDU, 4:PROJECT, 5:SKILL） */
    private Long id;

    private Integer moduleType;

    /** 模块内容（任意 JSON） */
    private Map<String, Object> moduleData;

    /** 排序序号 */
    private Integer sortOrder;
}
