package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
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
@TableName("diagnosis")
public class Diagnosis implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private Long resumeId;

    private int totalScore;

    private DimensionScoreConfig dimensionScore;

    private AdvicesConfig advices;

    private int aiPolishCount;

    private LocalDateTime createTime;

    private byte isDeleted;

}
