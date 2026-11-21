package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 更新简历内容模块请求体
 * <p>
 * moduleData 为任意 JSON：各模块结构不同（BASIC/WORK/EDU/PROJECT/SKILL/CUSTOM），
 * 由前端驱动 schema，后端仅负责原样存取。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContentUpdateDTO {

    /** 模块类型（1:BASIC, 2:WORK, 3:EDU, 4:PROJECT, 5:SKILL, 6:CUSTOM） */
    private Integer moduleType;

    /** 模块内容（任意 JSON 结构） */
    private Map<String, Object> moduleData;
}
