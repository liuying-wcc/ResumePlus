package com.wcc.server.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.JobCreateDTO;
import com.wcc.pojo.dto.JobUpdateDTO;
import com.wcc.pojo.entity.Company;
import com.wcc.pojo.entity.Job;
import com.wcc.pojo.entity.Recruiter;
import com.wcc.pojo.enums.JobTypeEnum;
import com.wcc.pojo.enums.RecruitmentStatusEnum;
import com.wcc.pojo.vo.JobDetailVO;
import com.wcc.pojo.vo.JobListVO;
import com.wcc.pojo.vo.JobMarketVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.PrivilegeVO;
import com.wcc.server.repository.CompanyRepository;
import com.wcc.server.repository.JobRepository;
import com.wcc.server.repository.RecruiterRepository;
import com.wcc.server.service.JobService;
import com.wcc.server.service.PayOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class JobServiceImpl implements JobService {

    private final JobRepository jobRepository;
    private final RecruiterRepository recruiterRepository;
    private final CompanyRepository companyRepository;
    private final PayOrderService payOrderService;

    /** 免费用户可发布职位数上限 */
    private static final int DEFAULT_FREE_JOB_LIMIT = 5;

    @Override
    public PageResult<JobMarketVO> listPublicJobs(int page, int size, String city, String keyword) {
        IPage<Job> jobPage = jobRepository.lambdaQuery()
                .eq(Job::getStatus, RecruitmentStatusEnum.RECRUITING)
                .like(StringUtils.hasText(city), Job::getCity, city)
                .and(StringUtils.hasText(keyword), w -> w
                        .like(Job::getTitle, keyword)
                        .or()
                        .like(Job::getDescription, keyword))
                .orderByDesc(Job::getUpdateTime)
                .page(new Page<>(page, size));

        // 批量查公司名，避免 N+1
        List<Long> companyIds = jobPage.getRecords().stream()
                .map(Job::getCompanyId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, String> companyNameMap = companyIds.isEmpty() ? Map.of()
                : companyRepository.listByIds(companyIds).stream()
                        .collect(Collectors.toMap(Company::getId, Company::getCompanyName));

        List<JobMarketVO> voList = jobPage.getRecords().stream()
                .map(j -> JobMarketVO.builder()
                        .id(j.getId())
                        .title(j.getTitle())
                        .companyName(j.getCompanyId() == null ? null : companyNameMap.get(j.getCompanyId()))
                        .jobType(j.getJobType().getCode())
                        .salaryRange(j.getSalaryRange())
                        .city(j.getCity())
                        .experienceYear(j.getExperienceYear())
                        .educationLevel(j.getEducationLevel())
                        .build())
                .toList();
        return PageResult.of(jobPage, voList);
    }

    @Override
    public JobDetailVO getPublicJob(Long id) {
        Job job = jobRepository.getById(id);
        if (job == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "职位不存在");
        }
        Company company = job.getCompanyId() == null
                ? null : companyRepository.getById(job.getCompanyId());
        return toDetailVO(job, company == null ? null : company.getCompanyName());
    }

    @Override
    public Long createJob(Long userId, JobCreateDTO dto) {
        Recruiter recruiter = getRecruiter(userId);
        Company company = recruiter.getCompanyId() == null
                ? null : companyRepository.getById(recruiter.getCompanyId());

        // 企业已认证才能发布职位
        if (company == null || company.getAuthStatus() != (byte) 2) {
            throw new BaseException(ErrorCode.FORBIDDEN, "企业未认证，暂不能发布职位");
        }
        if (dto.getTitle() == null || dto.getTitle().isBlank()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "职位名称不能为空");
        }
        if (dto.getJobType() == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请选择招聘类型");
        }

        // 发布数量限制：免费默认 5 个，VIP 按套餐 maxJobCount
        Long jobCount = jobRepository.lambdaQuery()
                .eq(Job::getRecruiterId, recruiter.getId())
                .count();
        int maxJobs = getMaxJobCount(userId);
        if (jobCount != null && jobCount >= maxJobs) {
            throw new BaseException(ErrorCode.JOB_CAPACITY_EXCEEDED, "职位数量已达上限（最多 " + maxJobs + " 个），请升级企业套餐");
        }

        LocalDateTime now = LocalDateTime.now();
        Job job = Job.builder()
                .recruiterId(recruiter.getId())
                .companyId(company.getId())
                .title(dto.getTitle())
                .category(dto.getCategory())
                .jobType(resolveJobType(dto.getJobType()))
                .salaryRange(dto.getSalaryRange())
                .city(dto.getCity())
                .experienceYear(dto.getExperienceYear())
                .educationLevel(dto.getEducationLevel())
                .description(dto.getDescription())
                .requirement(dto.getRequirement())
                .status(RecruitmentStatusEnum.RECRUITING)
                .isAiOptimized((byte) 0)
                .createTime(now)
                .updateTime(now)
                .createUser(userId)
                .updateUser(userId)
                .isDeleted((byte) 0)
                .build();
        jobRepository.save(job);
        return job.getId();
    }

    @Override
    public PageResult<JobListVO> listMyJobs(Long userId, int page, int size) {
        Recruiter recruiter = getRecruiter(userId);
        IPage<Job> jobPage = jobRepository.lambdaQuery()
                .eq(Job::getRecruiterId, recruiter.getId())
                .orderByDesc(Job::getUpdateTime)
                .page(new Page<>(page, size));

        Company company = recruiter.getCompanyId() == null
                ? null : companyRepository.getById(recruiter.getCompanyId());
        String companyName = company == null ? null : company.getCompanyName();

        List<JobListVO> voList = jobPage.getRecords().stream()
                .map(j -> toListVO(j, companyName))
                .toList();
        return PageResult.of(jobPage, voList);
    }

    @Override
    public JobDetailVO getJob(Long id, Long userId) {
        Job job = getOwnedJob(id, userId);
        Company company = job.getCompanyId() == null
                ? null : companyRepository.getById(job.getCompanyId());
        return toDetailVO(job, company == null ? null : company.getCompanyName());
    }

    @Override
    public void updateJob(Long id, Long userId, JobUpdateDTO dto) {
        // 企业须保持已认证才能继续维护职位
        Recruiter recruiter = getRecruiter(userId);
        Company company = recruiter.getCompanyId() == null
                ? null : companyRepository.getById(recruiter.getCompanyId());
        if (company == null || company.getAuthStatus() != (byte) 2) {
            throw new BaseException(ErrorCode.FORBIDDEN, "企业未认证，暂不能维护职位");
        }
        Job job = getOwnedJob(id, userId);
        if (dto.getTitle() != null && !dto.getTitle().isBlank()) job.setTitle(dto.getTitle());
        if (dto.getCategory() != null) job.setCategory(dto.getCategory());
        if (dto.getJobType() != null) job.setJobType(resolveJobType(dto.getJobType()));
        if (dto.getSalaryRange() != null) job.setSalaryRange(dto.getSalaryRange());
        if (dto.getCity() != null) job.setCity(dto.getCity());
        if (dto.getExperienceYear() != null) job.setExperienceYear(dto.getExperienceYear());
        if (dto.getEducationLevel() != null) job.setEducationLevel(dto.getEducationLevel());
        if (dto.getDescription() != null) job.setDescription(dto.getDescription());
        if (dto.getRequirement() != null) job.setRequirement(dto.getRequirement());
        job.setUpdateTime(LocalDateTime.now());
        job.setUpdateUser(userId);
        jobRepository.updateById(job);
    }

    @Override
    public void deleteJob(Long id, Long userId) {
        getOwnedJob(id, userId);
        jobRepository.removeById(id);
    }

    @Override
    public void updateJobStatus(Long id, Long userId, Integer status) {
        Job job = getOwnedJob(id, userId);
        job.setStatus(resolveStatus(status));
        job.setUpdateTime(LocalDateTime.now());
        job.setUpdateUser(userId);
        jobRepository.updateById(job);
    }

    // ==================== 内部方法 ====================

    /** 读取可发布职位数上限：VIP 取套餐 maxJobCount，否则免费默认值 */
    private int getMaxJobCount(Long userId) {
        PrivilegeVO privilege = payOrderService.getMyPrivilege(userId);
        if (Boolean.TRUE.equals(privilege.getIsVip()) && privilege.getMaxJobCount() != null) {
            return privilege.getMaxJobCount();
        }
        return DEFAULT_FREE_JOB_LIMIT;
    }

    private Recruiter getRecruiter(Long userId) {
        Recruiter recruiter = recruiterRepository.lambdaQuery()
                .eq(Recruiter::getUserId, userId)
                .one();
        if (recruiter == null) {
            throw new BaseException(ErrorCode.FORBIDDEN, "请先完善企业信息");
        }
        return recruiter;
    }

    private Job getOwnedJob(Long id, Long userId) {
        Recruiter recruiter = getRecruiter(userId);
        Job job = jobRepository.getById(id);
        if (job == null || !job.getRecruiterId().equals(recruiter.getId())) {
            throw new BaseException(ErrorCode.NOT_FOUND, "职位不存在");
        }
        return job;
    }

    private JobTypeEnum resolveJobType(Integer code) {
        for (JobTypeEnum e : JobTypeEnum.values()) {
            if (e.getCode().equals(code)) {
                return e;
            }
        }
        throw new BaseException(ErrorCode.INVALID_ARGUMENT, "无效的招聘类型: " + code);
    }

    private RecruitmentStatusEnum resolveStatus(Integer code) {
        for (RecruitmentStatusEnum e : RecruitmentStatusEnum.values()) {
            if (e.getCode().equals(code)) {
                return e;
            }
        }
        throw new BaseException(ErrorCode.INVALID_ARGUMENT, "无效的职位状态: " + code);
    }

    private JobListVO toListVO(Job j, String companyName) {
        return JobListVO.builder()
                .id(j.getId())
                .title(j.getTitle())
                .companyName(companyName)
                .jobType(j.getJobType().getCode())
                .salaryRange(j.getSalaryRange())
                .city(j.getCity())
                .status(j.getStatus().getCode())
                .updateTime(j.getUpdateTime())
                .build();
    }

    private JobDetailVO toDetailVO(Job j, String companyName) {
        return JobDetailVO.builder()
                .id(j.getId())
                .title(j.getTitle())
                .category(j.getCategory())
                .jobType(j.getJobType().getCode())
                .salaryRange(j.getSalaryRange())
                .city(j.getCity())
                .experienceYear(j.getExperienceYear())
                .educationLevel(j.getEducationLevel())
                .description(j.getDescription())
                .requirement(j.getRequirement())
                .status(j.getStatus().getCode())
                .companyName(companyName)
                .isAiOptimized(j.getIsAiOptimized() == 1)
                .createTime(j.getCreateTime())
                .updateTime(j.getUpdateTime())
                .build();
    }
}
