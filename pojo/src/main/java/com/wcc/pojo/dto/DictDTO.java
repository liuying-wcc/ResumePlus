package com.wcc.pojo.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 字典项增改请求体（管理后台）
 */
@Data
public class DictDTO implements Serializable {

    /** 字典类型编码 */
    private String type;

    /** 字典类型名称（展示用） */
    private String typeName;

    /** 字典键 */
    private String code;

    /** 字典值（显示文本） */
    private String label;

    /** 排序 */
    private Integer sort;

    /** 是否启用（0/1） */
    private Integer isActive;
}
