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
import lombok.ToString;

/** 本机 AI 模型供应商配置实体（对应 ai_provider 表）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("ai_provider")
public class AiProvider implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String providerCode;

    private String name;

    private Boolean builtin;

    private String protocol;

    private String baseUrl;

    @ToString.Exclude
    private String apiKeyCiphertext;

    private Integer sortOrder;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
