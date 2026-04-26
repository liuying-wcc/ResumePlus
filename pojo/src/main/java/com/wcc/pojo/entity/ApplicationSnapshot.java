package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wcc.pojo.config.ResumeDataConfig;
import com.wcc.pojo.config.ResumeStyleConfig;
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
@TableName("application_snapshot")
public class ApplicationSnapshot implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private Long applicationId;

    private ResumeDataConfig resumeData;

    private ResumeStyleConfig styleConfigStyle;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private byte isDeleted;


}
