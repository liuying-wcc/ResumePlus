package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.wcc.pojo.config.CustomStyleConfig;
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
@TableName(value = "resume", autoResultMap = true)
public class Resume implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String title;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private CustomStyleConfig customStyleJson;

    private String language;

    private LocalDateTime lastCompileTime;

    private String targetJob;

    private String industry;

    private Long privacySettingId;

    private String highestEdu;

    private String collegeName;

    private Integer workYears;

    private String currentTitle;

    private Long templateId;

    private byte isTop;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Long createUser;

    private Long updateUser;

    private byte isDeleted;

}
