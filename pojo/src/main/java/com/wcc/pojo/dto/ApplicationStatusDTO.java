package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 投递状态流转请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationStatusDTO {

    /** 目标状态（2筛选中/3面试中/4已录用/5不合适） */
    private Integer status;

    /** 反馈意见（状态 5 不合适时必填） */
    private String feedbackMsg;
}
