package com.wcc.server.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wcc.common.context.UserContext;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.AdminDTO;
import com.wcc.pojo.dto.TemplateDTO;
import com.wcc.pojo.entity.Applicant;
import com.wcc.pojo.entity.Application;
import com.wcc.pojo.entity.Company;
import com.wcc.pojo.entity.Job;
import com.wcc.pojo.entity.SysAdmin;
import com.wcc.pojo.entity.SysUser;
import com.wcc.pojo.entity.Template;
import com.wcc.pojo.enums.AdminTypeEnum;
import com.wcc.pojo.enums.ApplicationStatus;
import com.wcc.pojo.enums.JobTypeEnum;
import com.wcc.pojo.enums.RecruitmentStatusEnum;
import com.wcc.pojo.enums.UserTypeEnum;
import com.wcc.pojo.vo.AdminVO;
import com.wcc.pojo.vo.DashboardVO;
import com.wcc.pojo.vo.JobListVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.SysUserVO;
import com.wcc.pojo.vo.TemplateDetailVO;
import com.wcc.pojo.vo.TemplateVO;
import com.wcc.server.repository.ApplicantRepository;
import com.wcc.server.repository.ApplicationRepository;
import com.wcc.server.repository.CompanyRepository;
import com.wcc.server.repository.InterviewRepository;
import com.wcc.server.repository.JobRepository;
import com.wcc.server.repository.RecruiterRepository;
import com.wcc.server.repository.SysAdminRepository;
import com.wcc.server.repository.SysUserRepository;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.AdminService;
import com.wcc.server.service.TemplateConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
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
    private final InterviewRepository interviewRepository;
    private final TemplateRepository templateRepository;
    private final TemplateConfigService templateConfigService;
    private final SysAdminRepository sysAdminRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public DashboardVO getDashboard() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime monthStart = now.toLocalDate().withDayOfMonth(1).atStartOfDay();
        LocalDateTime trendStart = now.toLocalDate().minusDays(13).atStartOfDay();

        Long pendingCompanies = companyRepository.lambdaQuery()
                .eq(Company::getAuthStatus, (byte) 1)
                .count();
        Long monthNew = sysUserRepository.lambdaQuery()
                .ge(SysUser::getCreateTime, monthStart)
                .count();
        Long interviews = interviewRepository.count();

        return DashboardVO.builder()
                .userCount(sysUserRepository.count())
                .applicantCount(applicantRepository.count())
                .recruiterCount(recruiterRepository.count())
                .companyCount(companyRepository.count())
                .pendingCompanyCount(pendingCompanies == null ? 0 : pendingCompanies)
                .jobCount(jobRepository.count())
                .applicationCount(applicationRepository.count())
                .interviewCount(interviews == null ? 0 : interviews)
                .monthNewUserCount(monthNew == null ? 0 : monthNew)
                .trend(buildTrend(trendStart))
                .jobTypeDist(buildJobTypeDist())
                .appStatusDist(buildAppStatusDist())
                .cityTop(buildCityTop())
                .recentUsers(buildRecentUsers())
                .recentApplications(buildRecentApplications())
                .build();
    }

    // ==================== 仪表盘聚合 ====================

    /** 近 14 天注册/投递趋势 */
    private List<DashboardVO.TrendPoint> buildTrend(LocalDateTime start) {
        LocalDate startDate = start.toLocalDate();
        List<DashboardVO.TrendPoint> points = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            points.add(DashboardVO.TrendPoint.builder()
                    .date(startDate.plusDays(i).toString())
                    .users(0).applications(0).build());
        }
        Map<LocalDate, Long> userByDay = sysUserRepository.lambdaQuery()
                .ge(SysUser::getCreateTime, start)
                .list().stream()
                .filter(u -> u.getCreateTime() != null)
                .collect(Collectors.groupingBy(u -> u.getCreateTime().toLocalDate(), Collectors.counting()));
        Map<LocalDate, Long> appByDay = applicationRepository.lambdaQuery()
                .ge(Application::getCreateTime, start)
                .list().stream()
                .filter(a -> a.getCreateTime() != null)
                .collect(Collectors.groupingBy(a -> a.getCreateTime().toLocalDate(), Collectors.counting()));
        for (DashboardVO.TrendPoint p : points) {
            LocalDate d = LocalDate.parse(p.getDate());
            p.setUsers(userByDay.getOrDefault(d, 0L));
            p.setApplications(appByDay.getOrDefault(d, 0L));
        }
        return points;
    }

    /** 职位类型分布 */
    private List<DashboardVO.NameValue> buildJobTypeDist() {
        Map<JobTypeEnum, Long> byType = jobRepository.list().stream()
                .filter(j -> j.getJobType() != null)
                .collect(Collectors.groupingBy(Job::getJobType, Collectors.counting()));
        return Arrays.stream(JobTypeEnum.values())
                .map(e -> DashboardVO.NameValue.builder()
                        .name(e.getName()).value(byType.getOrDefault(e, 0L)).build())
                .toList();
    }

    /** 投递状态分布 */
    private List<DashboardVO.NameValue> buildAppStatusDist() {
        Map<ApplicationStatus, Long> byStatus = applicationRepository.list().stream()
                .filter(a -> a.getStatus() != null)
                .collect(Collectors.groupingBy(Application::getStatus, Collectors.counting()));
        return Arrays.stream(ApplicationStatus.values())
                .map(e -> DashboardVO.NameValue.builder()
                        .name(e.getName()).value(byStatus.getOrDefault(e, 0L)).build())
                .toList();
    }

    /** 职位城市 TOP10 */
    private List<DashboardVO.NameValue> buildCityTop() {
        return jobRepository.lambdaQuery().isNotNull(Job::getCity).list().stream()
                .filter(j -> StringUtils.hasText(j.getCity()))
                .collect(Collectors.groupingBy(Job::getCity, Collectors.counting()))
                .entrySet().stream()
                .sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                .limit(10)
                .map(e -> DashboardVO.NameValue.builder().name(e.getKey()).value(e.getValue()).build())
                .toList();
    }

    /** 最新注册用户 */
    private List<DashboardVO.RecentUser> buildRecentUsers() {
        return sysUserRepository.lambdaQuery()
                .orderByDesc(SysUser::getCreateTime)
                .last("LIMIT 5")
                .list().stream()
                .map(u -> DashboardVO.RecentUser.builder()
                        .id(u.getId())
                        .username(u.getUserName())
                        .userType(u.getUserType() == null ? null : u.getUserType().getCode())
                        .createTime(u.getCreateTime())
                        .build())
                .toList();
    }

    /** 最新投递（含求职者/职位/企业） */
    private List<DashboardVO.RecentApplication> buildRecentApplications() {
        List<Application> apps = applicationRepository.lambdaQuery()
                .orderByDesc(Application::getCreateTime)
                .last("LIMIT 5")
                .list();
        if (apps.isEmpty()) {
            return List.of();
        }
        List<Long> applicantIds = apps.stream().map(Application::getApplicantId)
                .filter(Objects::nonNull).distinct().toList();
        List<Long> jobIds = apps.stream().map(Application::getJobId)
                .filter(Objects::nonNull).distinct().toList();

        Map<Long, Long> appUserMap = applicantIds.isEmpty() ? Map.of()
                : applicantRepository.listByIds(applicantIds).stream()
                        .collect(Collectors.toMap(Applicant::getId, Applicant::getUserId, (a, b) -> a));
        List<Job> jobs = jobIds.isEmpty() ? List.of() : jobRepository.listByIds(jobIds);
        Map<Long, Job> jobMap = jobs.stream().collect(Collectors.toMap(Job::getId, j -> j, (a, b) -> a));
        List<Long> companyIds = jobs.stream().map(Job::getCompanyId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, String> companyMap = companyIds.isEmpty() ? Map.of()
                : companyRepository.listByIds(companyIds).stream()
                        .collect(Collectors.toMap(Company::getId, Company::getCompanyName, (a, b) -> a));

        List<Long> userIds = appUserMap.values().stream().distinct().toList();
        Map<Long, String> userNameMap = userIds.isEmpty() ? Map.of()
                : sysUserRepository.listByIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, SysUser::getUserName, (a, b) -> a));

        return apps.stream().map(a -> {
            Long userId = appUserMap.get(a.getApplicantId());
            Job job = a.getJobId() == null ? null : jobMap.get(a.getJobId());
            return DashboardVO.RecentApplication.builder()
                    .id(a.getId())
                    .username(userNameMap.getOrDefault(userId, ""))
                    .jobTitle(job == null ? "" : job.getTitle())
                    .companyName(job == null || job.getCompanyId() == null
                            ? "" : companyMap.getOrDefault(job.getCompanyId(), ""))
                    .status(a.getStatus() == null ? null : a.getStatus().getCode())
                    .createTime(a.getCreateTime())
                    .build();
        }).toList();
    }

    @Override
    public PageResult<SysUserVO> listUsers(String username, Integer userType, Integer status, int page, int size) {
        IPage<SysUser> userPage = sysUserRepository.lambdaQuery()
                .like(StringUtils.hasText(username), SysUser::getUserName, username)
                .eq(userType != null, SysUser::getUserType, userType)
                .eq(status != null, SysUser::getStatus, status)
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
            throw new BaseException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        if (status == null || (status != 0 && status != 1)) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "无效的状态");
        }
        user.setStatus(status.byteValue());
        user.setUpdateTime(LocalDateTime.now());
        sysUserRepository.updateById(user);
    }

    @Override
    public PageResult<JobListVO> listAllJobs(String keyword, Integer status, Integer jobType, int page, int size) {
        IPage<Job> jobPage = jobRepository.lambdaQuery()
                .like(StringUtils.hasText(keyword), Job::getTitle, keyword)
                .eq(status != null, Job::getStatus, status)
                .eq(jobType != null, Job::getJobType, jobType)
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
            throw new BaseException(ErrorCode.NOT_FOUND, "职位不存在");
        }
        for (RecruitmentStatusEnum s : RecruitmentStatusEnum.values()) {
            if (s.getCode().equals(status)) {
                job.setStatus(s);
                job.setUpdateTime(LocalDateTime.now());
                jobRepository.updateById(job);
                return;
            }
        }
        throw new BaseException(ErrorCode.INVALID_ARGUMENT, "无效的职位状态");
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
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模板名称不能为空");
        }
        LocalDateTime now = LocalDateTime.now();
        Template t = Template.builder()
                .name(dto.getName())
                .thumbnail(dto.getThumbnail())
                .category(dto.getCategory())
                .configJson(templateConfigService.normalize(dto.getConfigJson()))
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
        if (dto.getConfigJson() != null) t.setConfigJson(templateConfigService.normalize(dto.getConfigJson()));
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

    // ==================== 管理员管理（仅超级） ====================

    @Override
    public List<AdminVO> listAdmins() {
        return sysAdminRepository.lambdaQuery()
                .orderByAsc(SysAdmin::getId)
                .list()
                .stream()
                .map(a -> {
                    SysUser u = sysUserRepository.getById(a.getUserId());
                    return AdminVO.builder()
                            .id(a.getId())
                            .userId(a.getUserId())
                            .username(u == null ? null : u.getUserName())
                            .realName(a.getRealName())
                            .adminType(a.getAdminType() == null ? null : a.getAdminType().getCode())
                            .createTime(u == null ? null : u.getCreateTime())
                            .build();
                })
                .toList();
    }

    @Override
    public void createAdmin(AdminDTO dto) {
        if (!StringUtils.hasText(dto.getUsername()) || !StringUtils.hasText(dto.getPassword())) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "用户名和密码不能为空");
        }
        Integer type = dto.getAdminType();
        if (type == null || AdminTypeEnum.fromCode(type) == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请选择正确的管理员职能");
        }
        Long exist = sysUserRepository.lambdaQuery()
                .eq(SysUser::getUserName, dto.getUsername())
                .eq(SysUser::getIsDeleted, (byte) 0)
                .count();
        if (exist != null && exist > 0) {
            throw new BaseException(ErrorCode.DUPLICATE_NAME, "用户名已存在");
        }
        LocalDateTime now = LocalDateTime.now();
        SysUser user = SysUser.builder()
                .userName(dto.getUsername())
                .passWord(passwordEncoder.encode(dto.getPassword()))
                .userType(UserTypeEnum.ADMIN)
                .status((byte) 1)
                .createTime(now)
                .updateTime(now)
                .isDeleted((byte) 0)
                .build();
        sysUserRepository.save(user);
        sysAdminRepository.save(SysAdmin.builder()
                .userId(user.getId())
                .realName(StringUtils.hasText(dto.getRealName()) ? dto.getRealName() : dto.getUsername())
                .adminType(AdminTypeEnum.fromCode(type))
                .isDeleted((byte) 0)
                .build());
    }

    @Override
    public void updateAdmin(Long id, AdminDTO dto) {
        SysAdmin admin = getAdminOrThrow(id);
        Integer type = dto.getAdminType();
        if (type != null && AdminTypeEnum.fromCode(type) == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请选择正确的管理员职能");
        }
        // 防止把自己从超级管理员降级锁死
        if (type != null && type != 0 && admin.getUserId().equals(UserContext.getUserId())
                && admin.getAdminType() != null && admin.getAdminType().getCode() == 0) {
            throw new BaseException(ErrorCode.FORBIDDEN, "不能移除自己的超级管理员身份");
        }
        if (type != null) {
            admin.setAdminType(AdminTypeEnum.fromCode(type));
        }
        if (StringUtils.hasText(dto.getRealName())) {
            admin.setRealName(dto.getRealName());
        }
        sysAdminRepository.updateById(admin);
        // 重置密码（password 非空时）
        if (StringUtils.hasText(dto.getPassword())) {
            SysUser user = sysUserRepository.getById(admin.getUserId());
            if (user != null) {
                user.setPassWord(passwordEncoder.encode(dto.getPassword()));
                user.setUpdateTime(LocalDateTime.now());
                sysUserRepository.updateById(user);
            }
        }
    }

    @Override
    public void deleteAdmin(Long id) {
        SysAdmin admin = getAdminOrThrow(id);
        if (admin.getUserId().equals(UserContext.getUserId())) {
            throw new BaseException(ErrorCode.FORBIDDEN, "不能删除自己的账号");
        }
        sysAdminRepository.removeById(admin.getId());
        sysUserRepository.removeById(admin.getUserId());
    }

    private SysAdmin getAdminOrThrow(Long id) {
        SysAdmin admin = sysAdminRepository.getById(id);
        if (admin == null || admin.getIsDeleted() == 1) {
            throw new BaseException(ErrorCode.NOT_FOUND, "管理员不存在");
        }
        return admin;
    }

    // ==================== 内部方法 ====================

    private Template getTemplateOrThrow(Long id) {
        Template t = templateRepository.getById(id);
        if (t == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "模板不存在");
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
                .configJson(t.getConfigJson())
                .build();
    }
}
