package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 企业审核请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompanyReviewDTO {

    /** 审核结果：2=通过，3=驳回 */
    private Integer status;

    /** 驳回原因（status=3 时必填） */
    private String rejectReason;
}
