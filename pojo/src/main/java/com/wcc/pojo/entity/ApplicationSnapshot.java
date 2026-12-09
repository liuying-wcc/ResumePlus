package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.wcc.pojo.config.ResumeStyleConfig;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 简历投递快照（投递瞬间冻结简历内容，防止投递后修改导致内容漂移）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "application_snapshot", autoResultMap = true)
public class ApplicationSnapshot implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long applicationId;

    /** 投递瞬间 resume_content 全量模块数据（schemaVersion=2，content 为有序独立模块列表） */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> resumeDataJson;

    /** 投递瞬间使用的模板样式配置（换肤） */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private ResumeStyleConfig styleConfigJson;

    private LocalDateTime createTime;

    private Long createUser;

    private byte isDeleted;
}
