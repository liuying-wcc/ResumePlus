package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 正式简历内容模块 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContentVO {

    private Long id;

    /** 模块类型编码（对应 ModuleTypeEnum） */
    private Integer moduleType;

    /** 模块内容 JSON */
    private Map<String, Object> moduleData;

    /** 排序序号 */
    private Integer sortOrder;

    /** 单模块跨窗口乐观锁版本号（resume_content.version） */
    private Long version;
}
