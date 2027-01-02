package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.wcc.pojo.enums.ModuleTypeEnum;
import lombok.*;

import java.io.Serializable;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "resume_content", autoResultMap = true)
public class ResumeContent implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private Long resumeId;

    private ModuleTypeEnum moduleType;

    /**
     * 单个模块内容 JSON；CUSTOM 直接保存 title/content，经历类模块包含内部条目
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> moduleData;

    private Integer sortOrder;

    private Long version;

    private byte isDeleted;

}
