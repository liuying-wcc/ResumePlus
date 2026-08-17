package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 更新职位请求体（不含 status，状态走独立接口）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobUpdateDTO {

    private String title;

    private String category;

    private Integer jobType;

    private String salaryRange;

    private String city;

    private String experienceYear;

    private String educationLevel;

    private String description;

    private String requirement;
}
