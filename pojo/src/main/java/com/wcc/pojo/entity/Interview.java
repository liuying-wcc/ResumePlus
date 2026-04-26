package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wcc.pojo.enums.InterviewStatusEnum;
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
@TableName("interview")
public class Interview implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private Long applicationId;

    private LocalDateTime interviewTime;

    private String location;

    private String interviewer;

    private InterviewStatusEnum status;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Long createUser;

    private Long updateUser;

    private byte isDeleted;

}
