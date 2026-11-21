package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 数据字典（前端下拉选项统一由后端维护，避免前端写死）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("sys_dictionary")
public class SysDictionary implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 字典类型编码（industry / major / company_scale / company_type / degree / study_type / job_degree） */
    private String type;

    /** 字典类型名称（展示用） */
    private String typeName;

    /** 字典键 */
    private String code;

    /** 字典值（显示文本） */
    private String label;

    /** 排序（升序） */
    private Integer sort;

    /** 是否启用（0=停用, 1=启用） */
    private byte isActive;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private byte isDeleted;
}
