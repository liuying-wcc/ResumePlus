package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 投递简历请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplyDTO {

    /** 目标职位 ID */
    private Long jobId;

    /** 使用的简历 ID */
    private Long resumeId;
}
