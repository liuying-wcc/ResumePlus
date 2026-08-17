package com.wcc.server.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.dto.TemplateDTO;
import com.wcc.pojo.entity.Company;
import com.wcc.pojo.entity.Job;
import com.wcc.pojo.entity.SysUser;
import com.wcc.pojo.entity.Template;
import com.wcc.pojo.enums.RecruitmentStatusEnum;
import com.wcc.pojo.vo.DashboardVO;
import com.wcc.pojo.vo.JobListVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.SysUserVO;
import com.wcc.pojo.vo.TemplateDetailVO;
import com.wcc.pojo.vo.TemplateVO;
import com.wcc.server.repository.ApplicantRepository;
import com.wcc.server.repository.ApplicationRepository;
import com.wcc.server.repository.CompanyRepository;
import com.wcc.server.repository.JobRepository;
import com.wcc.server.repository.RecruiterRepository;
import com.wcc.server.repository.SysUserRepository;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.AdminService;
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
public class AdminServiceImpl implements AdminService {

    private final SysUserRepository sysUserRepository;
    private final ApplicantRepository applicantRepository;
    private final RecruiterRepository recruiterRepository;
    private final CompanyRepository companyRepository;
    private final JobRepository jobRepository;
    private final ApplicationRepository applicationRepository;
    private final TemplateRepository templateRepository;

    @Override
    public DashboardVO getDashboard() {
        Long pendingCompanies = companyRepository.lambdaQuery()
                .eq(Company::getAuthStatus, (byte) 1)
                .count();
        return DashboardVO.builder()
                .userCount(sysUserRepository.count())
                .applicantCount(applicantRepository.count())
                .recruiterCount(recruiterRepository.count())
                .companyCount(companyRepository.count())
                .pendingCompanyCount(pendingCompanies == null ? 0 : pendingCompanies)
                .jobCount(jobRepository.count())
                .applicationCount(applicationRepository.count())
                .build();
    }

    @Override
    public PageResult<SysUserVO> listUsers(String username, int page, int size) {
        IPage<SysUser> userPage = sysUserRepository.lambdaQuery()
                .like(StringUtils.hasText(username), SysUser::getUserName, username)
                .orderByDesc(SysUser::getCreateTime)
                .page(new Page<>(page, size));

        List<SysUserVO> voList = userPage.getRecords().stream()
                .map(u -> SysUserVO.builder()
                        .id(u.getId())
                        .userName(u.getUserName())
                        .userType(u.getUserType().getCode())
                        .status((int) u.getStatus())
                        .createTime(u.getCreateTime())
                        .build())
                .toList();
        return PageResult.of(userPage, voList);
    }

    @Override
    public void updateUserStatus(Long id, Integer status) {
        SysUser user = sysUserRepository.getById(id);
        if (user == null) {
            throw new BaseException("用户不存在", 404);
        }
        if (status == null || (status != 0 && status != 1)) {
            throw new BaseException("无效的状态", 4001);
        }
        user.setStatus(status.byteValue());
        user.setUpdateTime(LocalDateTime.now());
        sysUserRepository.updateById(user);
    }

    @Override
    public PageResult<JobListVO> listAllJobs(String keyword, int page, int size) {
        IPage<Job> jobPage = jobRepository.lambdaQuery()
                .like(StringUtils.hasText(keyword), Job::getTitle, keyword)
                .orderByDesc(Job::getCreateTime)
                .page(new Page<>(page, size));

        List<Long> companyIds = jobPage.getRecords().stream()
                .map(Job::getCompanyId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, String> companyNameMap = companyIds.isEmpty() ? Map.of()
                : companyRepository.listByIds(companyIds).stream()
                        .collect(Collectors.toMap(Company::getId, Company::getCompanyName));

        List<JobListVO> voList = jobPage.getRecords().stream()
                .map(j -> JobListVO.builder()
                        .id(j.getId())
                        .title(j.getTitle())
                        .companyName(j.getCompanyId() == null ? null : companyNameMap.get(j.getCompanyId()))
                        .jobType(j.getJobType().getCode())
                        .salaryRange(j.getSalaryRange())
                        .city(j.getCity())
                        .status(j.getStatus().getCode())
                        .updateTime(j.getUpdateTime())
                        .build())
                .toList();
        return PageResult.of(jobPage, voList);
    }

    @Override
    public void updateJobStatus(Long id, Integer status) {
        Job job = jobRepository.getById(id);
        if (job == null) {
            throw new BaseException("职位不存在", 404);
        }
        for (RecruitmentStatusEnum s : RecruitmentStatusEnum.values()) {
            if (s.getCode().equals(status)) {
                job.setStatus(s);
                job.setUpdateTime(LocalDateTime.now());
                jobRepository.updateById(job);
                return;
            }
        }
        throw new BaseException("无效的职位状态", 4001);
    }

    // ==================== 模板管理 ====================

    @Override
    public List<TemplateVO> listTemplates() {
        return templateRepository.lambdaQuery()
                .eq(Template::getIsDeleted, (byte) 0)
                .orderByAsc(Template::getCreateTime)
                .list()
                .stream()
                .map(this::toListVO)
                .toList();
    }

    @Override
    public TemplateDetailVO getTemplate(Long id) {
        Template t = getTemplateOrThrow(id);
        return TemplateDetailVO.builder()
                .id(t.getId())
                .name(t.getName())
                .thumbnail(t.getThumbnail())
                .category(t.getCategory())
                .isPremium(t.getIsPremium() == 1)
                .configJson(t.getConfigJson())
                .build();
    }

    @Override
    public Long createTemplate(Long adminId, TemplateDTO dto) {
        if (dto.getName() == null || dto.getName().isBlank()) {
            throw new BaseException("模板名称不能为空", 4001);
        }
        LocalDateTime now = LocalDateTime.now();
        Template t = Template.builder()
                .name(dto.getName())
                .thumbnail(dto.getThumbnail())
                .category(dto.getCategory())
                .configJson(dto.getConfigJson())
                .isPremium(dto.getIsPremium() != null && dto.getIsPremium() ? (byte) 1 : (byte) 0)
                .createTime(now)
                .updateTime(now)
                .createUser(adminId)
                .updateUser(adminId)
                .isDeleted((byte) 0)
                .build();
        templateRepository.save(t);
        return t.getId();
    }

    @Override
    public void updateTemplate(Long id, Long adminId, TemplateDTO dto) {
        Template t = getTemplateOrThrow(id);
        if (dto.getName() != null && !dto.getName().isBlank()) t.setName(dto.getName());
        if (dto.getThumbnail() != null) t.setThumbnail(dto.getThumbnail());
        if (dto.getCategory() != null) t.setCategory(dto.getCategory());
        if (dto.getConfigJson() != null) t.setConfigJson(dto.getConfigJson());
        if (dto.getIsPremium() != null) t.setIsPremium(dto.getIsPremium() ? (byte) 1 : (byte) 0);
        t.setUpdateTime(LocalDateTime.now());
        t.setUpdateUser(adminId);
        templateRepository.updateById(t);
    }

    @Override
    public void deleteTemplate(Long id) {
        getTemplateOrThrow(id);
        templateRepository.removeById(id);
    }

    // ==================== 内部方法 ====================

    private Template getTemplateOrThrow(Long id) {
        Template t = templateRepository.getById(id);
        if (t == null) {
            throw new BaseException("模板不存在", 404);
        }
        return t;
    }

    private TemplateVO toListVO(Template t) {
        return TemplateVO.builder()
                .id(t.getId())
                .name(t.getName())
                .thumbnail(t.getThumbnail())
                .category(t.getCategory())
                .isPremium(t.getIsPremium() == 1)
                .build();
    }
}
