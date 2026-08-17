package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 简历接收箱列表 VO（招聘者视角）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InboxListVO {

    private Long id;

    /** 候选人姓名（取自快照 BASIC） */
    private String candidateName;

    /** 职位名称 */
    private String jobTitle;

    /** 投递状态 */
    private Integer status;

    /** 是否已收藏（人才库） */
    private Boolean isFavorite;

    /** 投递时间 */
    private LocalDateTime createTime;
}
