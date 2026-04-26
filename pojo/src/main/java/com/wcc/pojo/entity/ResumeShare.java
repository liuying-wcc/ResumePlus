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

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("resume_share")
public class ResumeShare implements Serializable {

    @TableId(type = IdType.AUTO )
    private String shareCode;

    private Long resumeId;

    private byte isPublic;

    private String password;

    private int viewCount;

    private LocalDateTime expireTime;

    private LocalDateTime createTime;

    private byte isDeleted;

}
