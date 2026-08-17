package com.wcc.server.service;

import com.wcc.pojo.dto.ApplyDTO;
import com.wcc.pojo.dto.ApplicationStatusDTO;
import com.wcc.pojo.dto.FavoriteDTO;
import com.wcc.pojo.dto.InterviewDTO;
import com.wcc.pojo.dto.InterviewUpdateDTO;
import com.wcc.pojo.vo.ApplicationDetailVO;
import com.wcc.pojo.vo.ApplicationListVO;
import com.wcc.pojo.vo.InboxListVO;
import com.wcc.pojo.vo.InterviewVO;
import com.wcc.pojo.vo.PageResult;

import java.util.List;

public interface ApplicationService {

    /**
     * 投递简历（生成 application + application_snapshot 快照，防止简历漂移）
     *
     * @return 投递 ID
     */
    Long apply(Long userId, ApplyDTO dto);

    /**
     * 我的投递列表（求职者视角，分页）
     */
    PageResult<ApplicationListVO> listMyApplications(Long userId, int page, int size);

    /**
     * 简历接收箱（招聘者视角，分页，可按状态/收藏筛选）
     */
    PageResult<InboxListVO> listInbox(Long userId, int page, int size, Integer status, Boolean favorite);

    /**
     * 投递详情（申请人或招聘者均可查看，含快照简历 + 面试列表）
     */
    ApplicationDetailVO getApplicationDetail(Long id, Long userId);

    /**
     * 投递状态流转（招聘者：2筛选中/3面试中/4已录用/5不合适）
     */
    void updateStatus(Long id, Long userId, ApplicationStatusDTO dto);

    /**
     * 人才库收藏/取消收藏（招聘者）
     */
    void toggleFavorite(Long id, Long userId, FavoriteDTO dto);

    /**
     * 创建面试邀约（招聘者，自动将投递状态置为面试中）
     *
     * @return 面试 ID
     */
    Long createInterview(Long id, Long userId, InterviewDTO dto);

    /**
     * 面试列表（申请人或招聘者）
     */
    List<InterviewVO> listInterviews(Long id, Long userId);

    /**
     * 更新面试（招聘者：改时间/完成/取消）
     */
    void updateInterview(Long id, Long interviewId, Long userId, InterviewUpdateDTO dto);
}
