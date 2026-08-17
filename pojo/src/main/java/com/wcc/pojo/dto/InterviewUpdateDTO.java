package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 更新面试请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InterviewUpdateDTO {

    private LocalDateTime interviewTime;

    private String location;

    private String interviewer;

    private String remark;

    /** 面试状态（0待面试/1已完成/2已取消），只更新状态时可只传此字段 */
    private Integer status;
}
