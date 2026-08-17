package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 面试邀约请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InterviewDTO {

    /** 面试开始时间 */
    private LocalDateTime interviewTime;

    /** 面试地点或在线会议链接 */
    private String location;

    /** 面试官 */
    private String interviewer;

    /** 备注 */
    private String remark;
}
