package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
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
@TableName(value = "template", autoResultMap = true)
public class Template implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private String name;

    private String thumbnail;

    private String category;

    @TableField(typeHandler = JacksonTypeHandler.class)
    private ResumeStyleConfig configJson;

    private byte isPremium;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Long createUser;

    private Long updateUser;

    private byte isDeleted;

}
