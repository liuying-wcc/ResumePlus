package com.wcc.server.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.config.ResumeStyleConfig;
import com.wcc.pojo.dto.ApplyDTO;
import com.wcc.pojo.dto.ApplicationStatusDTO;
import com.wcc.pojo.dto.FavoriteDTO;
import com.wcc.pojo.dto.InterviewDTO;
import com.wcc.pojo.dto.InterviewUpdateDTO;
import com.wcc.pojo.entity.Applicant;
import com.wcc.pojo.entity.Application;
import com.wcc.pojo.entity.ApplicationSnapshot;
import com.wcc.pojo.entity.Company;
import com.wcc.pojo.entity.Interview;
import com.wcc.pojo.entity.Job;
import com.wcc.pojo.entity.Recruiter;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.entity.Template;
import com.wcc.pojo.enums.ApplicationStatus;
import com.wcc.pojo.enums.InterviewStatusEnum;
import com.wcc.pojo.enums.RecruitmentStatusEnum;
import com.wcc.pojo.vo.ApplicationDetailVO;
import com.wcc.pojo.vo.ApplicationListVO;
import com.wcc.pojo.vo.InboxListVO;
import com.wcc.pojo.vo.InterviewVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.PrivilegeVO;
import com.wcc.server.repository.ApplicantRepository;
import com.wcc.server.repository.ApplicationRepository;
import com.wcc.server.repository.ApplicationSnapshotRepository;
import com.wcc.server.repository.CompanyRepository;
import com.wcc.server.repository.InterviewRepository;
import com.wcc.server.repository.JobRepository;
import com.wcc.server.repository.RecruiterRepository;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.ApplicationService;
import com.wcc.server.service.MsgInboxService;
import com.wcc.server.service.PayOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApplicationServiceImpl implements ApplicationService {

    private final ApplicationRepository applicationRepository;
    private final ApplicationSnapshotRepository applicationSnapshotRepository;
    private final InterviewRepository interviewRepository;
    private final ApplicantRepository applicantRepository;
    private final RecruiterRepository recruiterRepository;
    private final JobRepository jobRepository;
    private final CompanyRepository companyRepository;
    private final ResumeRepository resumeRepository;
    private final ResumeContentRepository resumeContentRepository;
    private final TemplateRepository templateRepository;
    private final MsgInboxService msgInboxService;
    private final PayOrderService payOrderService;
    private final StringRedisTemplate stringRedisTemplate;

    /** 免费招聘者每日可查看简历份数上限 */
    private static final int DEFAULT_FREE_DAILY_VIEW_LIMIT = 20;
    private static final String DAILY_VIEW_KEY_PREFIX = "view:resume-daily:";
    private static final long ONE_DAY_SECONDS = 24 * 60 * 60L;

    // ==================== 投递 ====================

    @Override
    @Transactional
    public Long apply(Long userId, ApplyDTO dto) {
        if (dto.getJobId() == null || dto.getResumeId() == null) {
            throw new BaseException("参数不完整", 4001);
        }
        Job job = jobRepository.getById(dto.getJobId());
        if (job == null || job.getStatus() != RecruitmentStatusEnum.RECRUITING) {
            throw new BaseException("职位不存在或已停止招聘", 4001);
        }
        Resume resume = resumeRepository.getById(dto.getResumeId());
        if (resume == null || !resume.getUserId().equals(userId)) {
            throw new BaseException("简历不存在", 4001);
        }

        // 懒建 applicant 行
        Applicant applicant = getOrCreateApplicant(userId);

        // 防重复投递
        Long dup = applicationRepository.lambdaQuery()
                .eq(Application::getApplicantId, applicant.getId())
                .eq(Application::getJobId, dto.getJobId())
                .count();
        if (dup != null && dup > 0) {
            throw new BaseException("您已投递过该职位", 4001);
        }

        LocalDateTime now = LocalDateTime.now();
        Application app = Application.builder()
                .applicantId(applicant.getId())
                .resumeId(resume.getId())
                .jobId(job.getId())
                .recruiterId(job.getRecruiterId())
                .status(ApplicationStatus.APPLIED)
                .isFavorite((byte) 0)
                .createTime(now)
                .updateTime(now)
                .createUser(userId)
                .updateUser(userId)
                .isDeleted((byte) 0)
                .build();
        try {
            applicationRepository.save(app);
        } catch (DuplicateKeyException e) {
            // 唯一索引兜底：并发下重复投递
            throw new BaseException("您已投递过该职位", 4001);
        }

        // 投递瞬间快照（冻结简历内容 + 模板样式）
        createSnapshot(app.getId(), userId, resume);
        return app.getId();
    }

    @Override
    public PageResult<ApplicationListVO> listMyApplications(Long userId, int page, int size) {
        Applicant applicant = applicantRepository.lambdaQuery()
                .eq(Applicant::getUserId, userId)
                .one();
        if (applicant == null) {
            return PageResult.of(new Page<>(page, size), List.of());
        }

        IPage<Application> appPage = applicationRepository.lambdaQuery()
                .eq(Application::getApplicantId, applicant.getId())
                .orderByDesc(Application::getCreateTime)
                .page(new Page<>(page, size));

        Map<Long, Job> jobMap = jobMapByIds(appPage.getRecords(), Application::getJobId);
        List<ApplicationListVO> voList = appPage.getRecords().stream()
                .map(a -> {
                    Job job = jobMap.get(a.getJobId());
                    Company company = job == null || job.getCompanyId() == null
                            ? null : companyRepository.getById(job.getCompanyId());
                    return ApplicationListVO.builder()
                            .id(a.getId())
                            .jobTitle(job == null ? null : job.getTitle())
                            .companyName(company == null ? null : company.getCompanyName())
                            .status(a.getStatus().getCode())
                            .createTime(a.getCreateTime())
                            .build();
                })
                .toList();
        return PageResult.of(appPage, voList);
    }

    @Override
    public PageResult<InboxListVO> listInbox(Long userId, int page, int size, Integer status, Boolean favorite) {
        Recruiter recruiter = getRecruiter(userId);
        IPage<Application> appPage = applicationRepository.lambdaQuery()
                .eq(Application::getRecruiterId, recruiter.getId())
                .eq(status != null, Application::getStatus, status == null ? null : resolveStatus(status))
                .eq(favorite != null, Application::getIsFavorite,
                        favorite != null && favorite ? (byte) 1 : (byte) 0)
                .orderByDesc(Application::getCreateTime)
                .page(new Page<>(page, size));

        Map<Long, Job> jobMap = jobMapByIds(appPage.getRecords(), Application::getJobId);
        // 批量取快照提取候选人姓名
        Map<Long, String> candidateNameMap = candidateNames(appPage.getRecords());

        List<InboxListVO> voList = appPage.getRecords().stream()
                .map(a -> {
                    Job job = jobMap.get(a.getJobId());
                    return InboxListVO.builder()
                            .id(a.getId())
                            .candidateName(candidateNameMap.getOrDefault(a.getId(), "候选人"))
                            .jobTitle(job == null ? null : job.getTitle())
                            .status(a.getStatus().getCode())
                            .isFavorite(a.getIsFavorite() == 1)
                            .createTime(a.getCreateTime())
                            .build();
                })
                .toList();
        return PageResult.of(appPage, voList);
    }

    @Override
    public ApplicationDetailVO getApplicationDetail(Long id, Long userId) {
        Application app = applicationRepository.getById(id);
        if (app == null) {
            throw new BaseException("投递不存在", 404);
        }
        // 申请人或招聘者均可查看
        boolean applicantOwner = app.getApplicantId() != null
                && isApplicantOwner(app.getApplicantId(), userId);
        boolean recruiterOwner = app.getRecruiterId() != null
                && isRecruiterOwner(app.getRecruiterId(), userId);
        if (!applicantOwner && !recruiterOwner) {
            throw new BaseException("投递不存在", 404);
        }

        Job job = jobRepository.getById(app.getJobId());
        Company company = job == null || job.getCompanyId() == null
                ? null : companyRepository.getById(job.getCompanyId());

        // 快照简历
        ApplicationSnapshot snapshot = applicationSnapshotRepository.lambdaQuery()
                .eq(ApplicationSnapshot::getApplicationId, id)
                .one();
        Map<String, Object> modules = snapshot == null || snapshot.getResumeDataJson() == null
                ? Map.of() : snapshot.getResumeDataJson();
        Map<String, Object> basic = modules.get("1") instanceof Map<?, ?> bm
                ? (Map<String, Object>) bm : Map.of();

        List<InterviewVO> interviews = interviewRepository.lambdaQuery()
                .eq(Interview::getApplicationId, id)
                .orderByAsc(Interview::getInterviewTime)
                .list()
                .stream()
                .map(this::toInterviewVO)
                .toList();

        // 招聘者查看他人投递 → 每日查看限额 + 无权益时手机号脱敏
        String candidatePhone = str(basic.get("phone"));
        if (recruiterOwner && !applicantOwner) {
            PrivilegeVO privilege = payOrderService.getMyPrivilege(userId);
            checkDailyViewLimit(userId, privilege);
            if (!Boolean.TRUE.equals(privilege.getCanViewPhone())) {
                candidatePhone = maskPhone(candidatePhone);
            }
        }

        return ApplicationDetailVO.builder()
                .id(app.getId())
                .jobId(job == null ? null : job.getId())
                .jobTitle(job == null ? null : job.getTitle())
                .companyName(company == null ? null : company.getCompanyName())
                .status(app.getStatus().getCode())
                .feedbackMsg(app.getFeedbackMsg())
                .createTime(app.getCreateTime())
                .snapshotModules(modules)
                .snapshotStyle(snapshot == null ? null : snapshot.getStyleConfigJson())
                .candidateName(str(basic.get("name")))
                .candidateTitle(str(basic.get("intent") instanceof Map<?, ?> intent ? intent.get("position") : null))
                .candidatePhone(candidatePhone)
                .candidateEmail(str(basic.get("email")))
                .interviews(interviews)
                .build();
    }

    // ==================== 状态流转 / 收藏 ====================

    @Override
    public void updateStatus(Long id, Long userId, ApplicationStatusDTO dto) {
        Recruiter recruiter = getRecruiter(userId);
        Application app = getOwnedByRecruiter(id, recruiter.getId());
        if (dto.getStatus() == null) {
            throw new BaseException("目标状态不能为空", 4001);
        }
        ApplicationStatus statusEnum = resolveStatus(dto.getStatus());
        if (statusEnum == ApplicationStatus.REJECTED
                && (dto.getFeedbackMsg() == null || dto.getFeedbackMsg().isBlank())) {
            throw new BaseException("标记不合适时必须填写反馈意见", 4001);
        }
        app.setStatus(statusEnum);
        app.setFeedbackMsg(dto.getFeedbackMsg());
        app.setUpdateTime(LocalDateTime.now());
        app.setUpdateUser(userId);
        applicationRepository.updateById(app);
    }

    @Override
    public void toggleFavorite(Long id, Long userId, FavoriteDTO dto) {
        Recruiter recruiter = getRecruiter(userId);
        Application app = getOwnedByRecruiter(id, recruiter.getId());
        boolean favorite = dto.getFavorite() != null && dto.getFavorite();
        app.setIsFavorite(favorite ? (byte) 1 : (byte) 0);
        app.setUpdateTime(LocalDateTime.now());
        app.setUpdateUser(userId);
        applicationRepository.updateById(app);
    }

    // ==================== 面试 ====================

    @Override
    @Transactional
    public Long createInterview(Long id, Long userId, InterviewDTO dto) {
        Recruiter recruiter = getRecruiter(userId);
        Application app = getOwnedByRecruiter(id, recruiter.getId());
        if (dto.getInterviewTime() == null) {
            throw new BaseException("请选择面试时间", 4001);
        }

        LocalDateTime now = LocalDateTime.now();
        Interview interview = Interview.builder()
                .applicationId(id)
                .interviewTime(dto.getInterviewTime())
                .location(dto.getLocation())
                .interviewer(dto.getInterviewer())
                .status(InterviewStatusEnum.PENDING)
                .remark(dto.getRemark())
                .createTime(now)
                .updateTime(now)
                .createUser(userId)
                .updateUser(userId)
                .isDeleted((byte) 0)
                .build();
        interviewRepository.save(interview);

        // 创建面试 → 投递状态自动置为面试中
        app.setStatus(ApplicationStatus.INTERVIEWING);
        app.setUpdateTime(now);
        app.setUpdateUser(userId);
        applicationRepository.updateById(app);

        // 业务联动：给求职者发面试邀请站内信（实时推送）
        Applicant applicant = applicantRepository.getById(app.getApplicantId());
        if (applicant != null) {
            Job job = jobRepository.getById(app.getJobId());
            String jobTitle = job == null ? "该职位" : job.getTitle();
            String text = "您好，您投递的「" + jobTitle + "」已通过筛选，现邀请您于 "
                    + dto.getInterviewTime().toString().replace("T", " ") + " 参加面试。"
                    + (dto.getLocation() == null ? "" : "地点：" + dto.getLocation());
            msgInboxService.sendSystemMessage(userId, applicant.getUserId(), "面试邀请", text);
        }

        return interview.getId();
    }

    @Override
    public List<InterviewVO> listInterviews(Long id, Long userId) {
        Application app = applicationRepository.getById(id);
        if (app == null) {
            throw new BaseException("投递不存在", 404);
        }
        boolean applicantOwner = app.getApplicantId() != null && isApplicantOwner(app.getApplicantId(), userId);
        boolean recruiterOwner = app.getRecruiterId() != null && isRecruiterOwner(app.getRecruiterId(), userId);
        if (!applicantOwner && !recruiterOwner) {
            throw new BaseException("投递不存在", 404);
        }
        return interviewRepository.lambdaQuery()
                .eq(Interview::getApplicationId, id)
                .orderByAsc(Interview::getInterviewTime)
                .list()
                .stream()
                .map(this::toInterviewVO)
                .toList();
    }

    @Override
    public void updateInterview(Long id, Long interviewId, Long userId, InterviewUpdateDTO dto) {
        Recruiter recruiter = getRecruiter(userId);
        getOwnedByRecruiter(id, recruiter.getId());

        Interview interview = interviewRepository.getById(interviewId);
        if (interview == null || !interview.getApplicationId().equals(id)) {
            throw new BaseException("面试不存在", 404);
        }
        if (dto.getInterviewTime() != null) interview.setInterviewTime(dto.getInterviewTime());
        if (dto.getLocation() != null) interview.setLocation(dto.getLocation());
        if (dto.getInterviewer() != null) interview.setInterviewer(dto.getInterviewer());
        if (dto.getRemark() != null) interview.setRemark(dto.getRemark());
        if (dto.getStatus() != null) interview.setStatus(resolveInterviewStatus(dto.getStatus()));
        interview.setUpdateTime(LocalDateTime.now());
        interview.setUpdateUser(userId);
        interviewRepository.updateById(interview);
    }

    // ==================== 内部方法 ====================

    private void createSnapshot(Long applicationId, Long userId, Resume resume) {
        List<ResumeContent> contents = resumeContentRepository.lambdaQuery()
                .eq(ResumeContent::getResumeId, resume.getId())
                .orderByAsc(ResumeContent::getSortOrder)
                .list();
        Map<String, Object> modules = new HashMap<>();
        for (ResumeContent c : contents) {
            modules.put(String.valueOf(c.getModuleType().getCode()), c.getModuleData());
        }

        ResumeStyleConfig style = null;
        if (resume.getTemplateId() != null) {
            Template template = templateRepository.getById(resume.getTemplateId());
            if (template != null) {
                style = template.getConfigJson();
            }
        }

        applicationSnapshotRepository.save(ApplicationSnapshot.builder()
                .applicationId(applicationId)
                .resumeDataJson(modules)
                .styleConfigJson(style)
                .createTime(LocalDateTime.now())
                .createUser(userId)
                .isDeleted((byte) 0)
                .build());
    }

    private Applicant getOrCreateApplicant(Long userId) {
        Applicant applicant = applicantRepository.lambdaQuery()
                .eq(Applicant::getUserId, userId)
                .one();
        if (applicant == null) {
            applicant = Applicant.builder()
                    .userId(userId)
                    .isDeleted((byte) 0)
                    .build();
            applicantRepository.save(applicant);
        }
        return applicant;
    }

    private Recruiter getRecruiter(Long userId) {
        Recruiter recruiter = recruiterRepository.lambdaQuery()
                .eq(Recruiter::getUserId, userId)
                .one();
        if (recruiter == null) {
            throw new BaseException("请先完善企业信息", 4001);
        }
        return recruiter;
    }

    private Application getOwnedByRecruiter(Long id, Long recruiterId) {
        Application app = applicationRepository.getById(id);
        if (app == null || !app.getRecruiterId().equals(recruiterId)) {
            throw new BaseException("投递不存在", 404);
        }
        return app;
    }

    private boolean isApplicantOwner(Long applicantId, Long userId) {
        Applicant applicant = applicantRepository.getById(applicantId);
        return applicant != null && applicant.getUserId().equals(userId);
    }

    private boolean isRecruiterOwner(Long recruiterId, Long userId) {
        Recruiter recruiter = recruiterRepository.getById(recruiterId);
        return recruiter != null && recruiter.getUserId().equals(userId);
    }

    private Map<Long, Job> jobMapByIds(List<Application> apps, Function<Application, Long> idFn) {
        List<Long> jobIds = apps.stream().map(idFn).filter(Objects::nonNull).distinct().toList();
        if (jobIds.isEmpty()) {
            return Map.of();
        }
        return jobRepository.listByIds(jobIds).stream()
                .collect(Collectors.toMap(Job::getId, Function.identity()));
    }

    /** 批量取投递候选人姓名（从快照 BASIC 模块） */
    private Map<Long, String> candidateNames(List<Application> apps) {
        if (apps.isEmpty()) {
            return Map.of();
        }
        List<Long> appIds = apps.stream().map(Application::getId).toList();
        List<ApplicationSnapshot> snapshots = applicationSnapshotRepository.lambdaQuery()
                .in(ApplicationSnapshot::getApplicationId, appIds)
                .list();
        Map<Long, String> result = new HashMap<>();
        for (ApplicationSnapshot s : snapshots) {
            Map<String, Object> modules = s.getResumeDataJson();
            if (modules != null && modules.get("1") instanceof Map<?, ?> basic) {
                Object name = basic.get("name");
                if (name != null) {
                    result.put(s.getApplicationId(), String.valueOf(name));
                }
            }
        }
        return result;
    }

    private ApplicationStatus resolveStatus(Integer code) {
        for (ApplicationStatus s : ApplicationStatus.values()) {
            if (s.getCode().equals(code)) {
                return s;
            }
        }
        throw new BaseException("无效的投递状态: " + code, 4001);
    }

    private InterviewStatusEnum resolveInterviewStatus(Integer code) {
        for (InterviewStatusEnum s : InterviewStatusEnum.values()) {
            if (s.getCode().equals(code)) {
                return s;
            }
        }
        throw new BaseException("无效的面试状态: " + code, 4001);
    }

    private InterviewVO toInterviewVO(Interview i) {
        return InterviewVO.builder()
                .id(i.getId())
                .applicationId(i.getApplicationId())
                .interviewTime(i.getInterviewTime())
                .location(i.getLocation())
                .interviewer(i.getInterviewer())
                .status(i.getStatus().getCode())
                .remark(i.getRemark())
                .build();
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    /**
     * 招聘者每日查看简历限额：Redis 日计数（key=view:resume-daily:{userId}:{yyyyMMdd}）
     * 免费默认 20 份/天，VIP 按套餐 dailyResumeLimit；超限抛 4029
     */
    private void checkDailyViewLimit(Long userId, PrivilegeVO privilege) {
        int limit = (Boolean.TRUE.equals(privilege.getIsVip()) && privilege.getDailyResumeLimit() != null)
                ? privilege.getDailyResumeLimit() : DEFAULT_FREE_DAILY_VIEW_LIMIT;
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String key = DAILY_VIEW_KEY_PREFIX + userId + ":" + date;

        Long count = stringRedisTemplate.opsForValue().increment(key);
        if (count != null && count == 1) {
            stringRedisTemplate.expire(key, ONE_DAY_SECONDS, TimeUnit.SECONDS);
        }
        if (count != null && count > limit) {
            throw new BaseException("今日查看简历已达上限（" + limit + " 份），请升级企业套餐", 4029);
        }
    }

    /** 手机号脱敏：13812345678 → 138****5678（长度不足 7 位则不处理） */
    private String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
