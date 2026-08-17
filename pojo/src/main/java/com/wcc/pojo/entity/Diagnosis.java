package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.wcc.pojo.config.AdvicesConfig;
import com.wcc.pojo.config.DimensionScoreConfig;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "diagnosis", autoResultMap = true)
public class Diagnosis implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private Long resumeId;

    private int totalScore;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private DimensionScoreConfig dimensionScores;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private AdvicesConfig advices;

    private int aiPolishCount;

    /** 乐观锁版本（并发润色计数防丢失） */
    @Version
    private Integer version;

    private LocalDateTime createTime;

    private byte isDeleted;

}
