package com.wcc.pojo.vo;

import com.wcc.pojo.config.ResumeStyleConfig;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 投递详情 VO（含快照简历，供招聘者查看投递瞬间的简历内容）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationDetailVO {

    private Long id;

    private Long jobId;

    /** 职位名称 */
    private String jobTitle;

    /** 企业名称 */
    private String companyName;

    /** 投递状态 */
    private Integer status;

    /** 招聘者反馈意见 */
    private String feedbackMsg;

    private LocalDateTime createTime;

    /** 快照：投递瞬间简历模块数据（schemaVersion=2，content 为有序独立模块列表） */
    private Map<String, Object> snapshotModules;

    /** 快照：投递瞬间模板样式 */
    private ResumeStyleConfig snapshotStyle;

    /** 候选人姓名（取自快照 BASIC 模块） */
    private String candidateName;

    /** 候选人求职意向 */
    private String candidateTitle;

    /** 候选人手机号 */
    private String candidatePhone;

    /** 候选人邮箱 */
    private String candidateEmail;

    /** 面试日程列表 */
    private List<InterviewVO> interviews;
}
