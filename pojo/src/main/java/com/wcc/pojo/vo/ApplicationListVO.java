package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 投递记录列表 VO（求职者视角）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationListVO {

    private Long id;

    /** 职位名称 */
    private String jobTitle;

    /** 企业名称 */
    private String companyName;

    /** 投递状态（1已投递/2筛选中/3面试中/4已录用/5不合适） */
    private Integer status;

    /** 投递时间 */
    private LocalDateTime createTime;
}
