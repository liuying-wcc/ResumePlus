package com.wcc.server.service;

import com.wcc.pojo.dto.JobCreateDTO;
import com.wcc.pojo.dto.JobUpdateDTO;
import com.wcc.pojo.vo.JobDetailVO;
import com.wcc.pojo.vo.JobListVO;
import com.wcc.pojo.vo.JobMarketVO;
import com.wcc.pojo.vo.PageResult;

public interface JobService {

    /**
     * 职位广场（公开）：仅招聘中职位，可按城市/关键词筛选
     */
    PageResult<JobMarketVO> listPublicJobs(int page, int size, String city, String keyword);

    /**
     * 职位详情（公开浏览）
     */
    JobDetailVO getPublicJob(Long id);

    /**
     * 发布职位（要求企业已认证 auth_status=2）
     *
     * @return 新职位 ID
     */
    Long createJob(Long userId, JobCreateDTO dto);

    /**
     * 我的职位列表（分页）
     */
    PageResult<JobListVO> listMyJobs(Long userId, int page, int size);

    /**
     * 职位详情
     */
    JobDetailVO getJob(Long id, Long userId);

    /**
     * 更新职位
     */
    void updateJob(Long id, Long userId, JobUpdateDTO dto);

    /**
     * 删除职位（软删除）
     */
    void deleteJob(Long id, Long userId);

    /**
     * 上下架（0下架/1招聘中/2暂停）
     */
    void updateJobStatus(Long id, Long userId, Integer status);
}
