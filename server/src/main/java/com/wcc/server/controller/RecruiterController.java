package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.ApplicationStatusDTO;
import com.wcc.pojo.dto.CompanyDTO;
import com.wcc.pojo.dto.FavoriteDTO;
import com.wcc.pojo.dto.InterviewDTO;
import com.wcc.pojo.dto.InterviewUpdateDTO;
import com.wcc.pojo.dto.JobCreateDTO;
import com.wcc.pojo.dto.JobStatusDTO;
import com.wcc.pojo.dto.JobUpdateDTO;
import com.wcc.pojo.vo.ApplicationDetailVO;
import com.wcc.pojo.vo.CompanyVO;
import com.wcc.pojo.vo.InboxListVO;
import com.wcc.pojo.vo.InterviewVO;
import com.wcc.pojo.vo.JobDetailVO;
import com.wcc.pojo.vo.JobListVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.server.service.ApplicationService;
import com.wcc.server.service.JobService;
import com.wcc.server.service.RecruiterService;

import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 招聘者端接口（需 ROLE_RECRUITER）
 */
@RestController
@RequestMapping("/recruiter")
@RequiredArgsConstructor
@Slf4j
public class RecruiterController {

    private final RecruiterService recruiterService;
    private final JobService jobService;
    private final ApplicationService applicationService;

    // ==================== 企业信息 ====================

    /**
     * 我的企业信息（未创建返回 data=null）
     */
    @GetMapping("/company")
    public Result<CompanyVO> getMyCompany() {
        return Result.ok(recruiterService.getMyCompany(UserContext.getUserId()));
    }

    /**
     * 保存草稿（不改变认证状态）
     */
    @PostMapping("/company")
    public Result<?> saveCompanyDraft(@RequestBody CompanyDTO dto) {
        recruiterService.saveCompanyDraft(UserContext.getUserId(), dto);
        return Result.ok(null);
    }

    /**
     * 提交认证（校验必填，状态置认证中）
     */
    @PostMapping("/company/submit")
    public Result<?> submitCompany(@RequestBody CompanyDTO dto) {
        recruiterService.submitCompany(UserContext.getUserId(), dto);
        log.info("企业提交认证: userId={}, companyName={}", UserContext.getUserId(), dto.getCompanyName());
        return Result.ok(null);
    }

    // ==================== 职位管理 ====================

    /**
     * 我的职位列表（分页）
     */
    @GetMapping("/jobs")
    public Result<PageResult<JobListVO>> listMyJobs(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(jobService.listMyJobs(UserContext.getUserId(), page, size));
    }

    /**
     * 发布职位（要求企业已认证）
     */
    @PostMapping("/jobs")
    public Result<Long> createJob(@RequestBody JobCreateDTO dto) {
        Long jobId = jobService.createJob(UserContext.getUserId(), dto);
        log.info("发布职位: userId={}, jobId={}, title={}", UserContext.getUserId(), jobId, dto.getTitle());
        return Result.ok(jobId);
    }

    /**
     * 职位详情
     */
    @GetMapping("/jobs/{id}")
    public Result<JobDetailVO> getJob(@PathVariable Long id) {
        return Result.ok(jobService.getJob(id, UserContext.getUserId()));
    }

    /**
     * 更新职位
     */
    @PutMapping("/jobs/{id}")
    public Result<?> updateJob(@PathVariable Long id, @RequestBody JobUpdateDTO dto) {
        jobService.updateJob(id, UserContext.getUserId(), dto);
        return Result.ok(null);
    }

    /**
     * 删除职位（软删除）
     */
    @DeleteMapping("/jobs/{id}")
    public Result<?> deleteJob(@PathVariable Long id) {
        jobService.deleteJob(id, UserContext.getUserId());
        log.info("删除职位: userId={}, jobId={}", UserContext.getUserId(), id);
        return Result.ok(null);
    }

    /**
     * 职位上下架（0下架/1招聘中/2暂停）
     */
    @PutMapping("/jobs/{id}/status")
    public Result<?> updateJobStatus(@PathVariable Long id, @RequestBody JobStatusDTO dto) {
        jobService.updateJobStatus(id, UserContext.getUserId(), dto.getStatus());
        return Result.ok(null);
    }

    // ==================== 简历接收箱 ====================

    /**
     * 收到的投递（分页，可按状态/收藏筛选）
     */
    @GetMapping("/applications/inbox")
    public Result<PageResult<InboxListVO>> inbox(
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Boolean favorite,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(applicationService.listInbox(
                UserContext.getUserId(), page, size, status, favorite));
    }

    /**
     * 投递详情（含快照简历 + 面试）
     */
    @GetMapping("/applications/{id}")
    public Result<ApplicationDetailVO> getApplication(@PathVariable Long id) {
        return Result.ok(applicationService.getApplicationDetail(id, UserContext.getUserId()));
    }

    /**
     * 投递状态流转（2筛选中/3面试中/4已录用/5不合适）
     */
    @PutMapping("/applications/{id}/status")
    public Result<?> updateStatus(@PathVariable Long id, @RequestBody ApplicationStatusDTO dto) {
        applicationService.updateStatus(id, UserContext.getUserId(), dto);
        log.info("投递状态流转: userId={}, appId={}, status={}", UserContext.getUserId(), id, dto.getStatus());
        return Result.ok(null);
    }

    /**
     * 人才库收藏/取消收藏
     */
    @PutMapping("/applications/{id}/favorite")
    public Result<?> toggleFavorite(@PathVariable Long id, @RequestBody FavoriteDTO dto) {
        applicationService.toggleFavorite(id, UserContext.getUserId(), dto);
        return Result.ok(null);
    }

    // ==================== 面试 ====================

    /**
     * 创建面试邀约（自动置投递为面试中）
     */
    @PostMapping("/applications/{id}/interviews")
    public Result<Long> createInterview(@PathVariable Long id, @RequestBody InterviewDTO dto) {
        Long interviewId = applicationService.createInterview(id, UserContext.getUserId(), dto);
        log.info("创建面试邀约: appId={}, interviewId={}", id, interviewId);
        return Result.ok(interviewId);
    }

    /**
     * 面试列表
     */
    @GetMapping("/applications/{id}/interviews")
    public Result<List<InterviewVO>> listInterviews(@PathVariable Long id) {
        return Result.ok(applicationService.listInterviews(id, UserContext.getUserId()));
    }

    /**
     * 更新面试（改时间/完成/取消）
     */
    @PutMapping("/applications/{id}/interviews/{interviewId}")
    public Result<?> updateInterview(@PathVariable Long id,
                                     @PathVariable Long interviewId,
                                     @RequestBody InterviewUpdateDTO dto) {
        applicationService.updateInterview(id, interviewId, UserContext.getUserId(), dto);
        return Result.ok(null);
    }
}
