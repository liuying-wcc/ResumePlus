package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 面试日程 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InterviewVO {

    private Long id;

    private Long applicationId;

    /** 面试开始时间 */
    private LocalDateTime interviewTime;

    /** 面试地点或在线链接 */
    private String location;

    /** 面试官 */
    private String interviewer;

    /** 状态（0待面试/1已完成/2已取消） */
    private Integer status;

    /** 备注 */
    private String remark;
}
