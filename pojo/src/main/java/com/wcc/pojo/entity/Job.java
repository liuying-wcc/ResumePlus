package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wcc.pojo.enums.JobTypeEnum;
import com.wcc.pojo.enums.RecruitmentStatusEnum;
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
@TableName("job")
public class Job implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private Long recruiterId;

    private Long companyId;

    private String title;

    private String category;

    private JobTypeEnum jobType;

    private String salaryRange;

    private String city;

    private String experienceYear;

    private String educationLevel;

    private String description;

    private String requirement;

    private RecruitmentStatusEnum status;

    private byte isAiOptimized;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Long createUser;

    private Long updateUser;

    private byte isDeleted;

}
