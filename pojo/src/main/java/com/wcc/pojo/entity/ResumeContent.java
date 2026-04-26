package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wcc.pojo.config.ModuleDataConfig;
import com.wcc.pojo.enums.ModuleTypeEnum;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("resume_content")
public class ResumeContent implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private Long resumeId;

    private ModuleTypeEnum moduleType;

    private ModuleDataConfig moduleData;

    private int sort_order;

    private byte isDeleted;

}
