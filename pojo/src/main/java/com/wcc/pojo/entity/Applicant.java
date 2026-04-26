package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wcc.pojo.enums.JobStatusEnum;
import com.wcc.pojo.enums.JobTypeEnum;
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
@TableName("applicant")
public class Applicant implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String realName;

    private byte gender;

    private String phone;

    private String email;

    private JobTypeEnum jobType;

    private JobStatusEnum jobStatus;

    private LocalDateTime birthDate;

    private String currentCity;

    private byte isDeleted;


}
