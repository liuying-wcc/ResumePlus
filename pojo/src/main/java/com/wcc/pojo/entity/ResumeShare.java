package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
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

    /** 乐观锁版本（并发 view_count 防丢失） */
    @Version
    private Integer version;

    private LocalDateTime expireTime;

    private LocalDateTime createTime;

    private byte isDeleted;

}
