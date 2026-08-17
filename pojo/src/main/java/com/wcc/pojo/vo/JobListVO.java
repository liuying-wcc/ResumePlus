package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 职位列表项 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobListVO {

    private Long id;

    /** 职位名称 */
    private String title;

    /** 所属企业名称 */
    private String companyName;

    /** 招聘类型（1校招/2社招/3实习/4兼职/5海外） */
    private Integer jobType;

    /** 薪资范围 */
    private String salaryRange;

    /** 工作城市 */
    private String city;

    /** 职位状态（0下架/1招聘中/2暂停） */
    private Integer status;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
