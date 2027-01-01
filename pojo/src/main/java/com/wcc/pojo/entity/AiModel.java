package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 本机 AI 模型配置实体（对应 ai_model 表；唯一默认约束由数据库生成列保证）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("ai_model")
public class AiModel implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long providerId;

    private String modelCode;

    private String modelName;

    private String modelId;

    private Boolean builtin;

    private Integer contextLimit;

    private Integer maxOutputTokens;

    private Boolean enabled;

    private Boolean isDefault;

    private String lastTestStatus;

    private LocalDateTime lastTestedAt;

    private String lastTestError;

    private Integer sortOrder;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
