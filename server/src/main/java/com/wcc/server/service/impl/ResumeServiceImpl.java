package com.wcc.server.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.ResumeCreateDTO;
import com.wcc.pojo.dto.ResumeUpdateDTO;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.entity.Template;
import com.wcc.pojo.vo.ContentVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.ResumeDetailVO;
import com.wcc.pojo.vo.ResumeListVO;
import com.wcc.pojo.vo.VersionVO;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.JobService;
import com.wcc.server.service.ResumeContentService;
import com.wcc.server.service.ResumeConversations;
import com.wcc.server.service.ResumeReadService;
import com.wcc.server.service.ResumeService;
import com.wcc.server.service.WriteIdempotencyService;
import com.wcc.server.utils.ModuleDocuments;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ResumeServiceImpl implements ResumeService {

    private static final String COPY_SUFFIX = "（副本）";
    private static final Set<String> SUPPORTED_LANGUAGES = Set.of("zh-CN", "en-US");
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final ResumeReadService readGuard;
    private final ResumeConversations conversations;
    private final ResumeContentService contentService;
    private final JobService jobService;
    private final WriteIdempotencyService idempotency;
    private final ResumeRepository resumeRepository;
    private final ResumeContentRepository resumeContentRepository;
    private final TemplateRepository templateRepository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public Long createResume(Long userId, ResumeCreateDTO dto, Long queryJobId, String idempotencyKey) {
        if (dto == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请填写简历信息");
        }
        Long targetJobId = resolveJobId(queryJobId, dto.getJobId());
        String title = dto.getTitle() == null ? "" : dto.getTitle().trim();
        if (title.isEmpty() || title.length() > 100) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "简历名称须为 1 至 100 个字符");
        }
        if (dto.getTemplateId() == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "请选择简历模板");
        }

        return idempotency.execute(userId, idempotencyKey,
                Arrays.asList("resume:create", targetJobId, title, dto.getTemplateId(), dto.getTargetJob(), dto.getIndustry()),
                () -> {
                    if (targetJobId != null) {
                        jobService.lockJob(userId, targetJobId, true);
                    }
                    Template template = templateRepository.getById(dto.getTemplateId());
                    if (template == null || template.getIsDeleted() != 0) {
                        throw new BaseException(ErrorCode.NOT_FOUND, "模板不存在");
                    }

                    LocalDateTime now = LocalDateTime.now();
                    String lang = template.getConfigJson() != null
                            && template.getConfigJson().getOptions() != null
                            && "en".equals(template.getConfigJson().getOptions().get("labelLanguage"))
                            ? "en-US"
                            : "zh-CN";

                    Resume resume = Resume.builder()
                            .userId(userId)
                            .jobId(targetJobId)
                            .title(title)
                            .templateId(dto.getTemplateId())
                            .targetJob(dto.getTargetJob())
                            .industry(dto.getIndustry())
                            .language(lang)
                            .lastCompileTime(now)
                            .createTime(now)
                            .updateTime(now)
                            .version(1L)
                            .isTop((byte) 0)
                            .isDeleted((byte) 0)
                            .build();
                    resumeRepository.save(resume);

                    contentService.initialize(resume.getId(), userId);
                    return resume.getId();
                });
    }

    @Override
    public PageResult<ResumeListVO> listResumes(Long userId, int page, int size, Long jobId, boolean ignoreTop) {
        if (page < 1 || size < 1 || size > 100) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "分页参数不正确");
        }
        var query = resumeRepository.lambdaQuery()
                .eq(Resume::getUserId, userId)
                .isNull(jobId != null && jobId == 0, Resume::getJobId)
                .eq(jobId != null && jobId != 0, Resume::getJobId, jobId);
        if (!ignoreTop) {
            query.orderByDesc(Resume::getIsTop);
        }
        IPage<Resume> resumePage = query
                .orderByDesc(Resume::getUpdateTime)
                .orderByDesc(Resume::getId)
                .page(new Page<>(page, size));

        List<Long> templateIds = resumePage.getRecords().stream()
                .map(Resume::getTemplateId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, String> templateNameMap = templateIds.isEmpty() ? Map.of()
                : templateRepository.listByIds(templateIds).stream()
                        .collect(Collectors.toMap(Template::getId, Template::getName));

        List<ResumeListVO> voList = resumePage.getRecords().stream()
                .map(r -> ResumeListVO.builder()
                        .id(r.getId())
                        .jobId(r.getJobId())
                        .title(r.getTitle())
                        .templateId(r.getTemplateId())
                        .templateName(r.getTemplateId() == null ? null : templateNameMap.get(r.getTemplateId()))
                        .targetJob(r.getTargetJob())
                        .language(r.getLanguage())
                        .lastCompileTime(r.getLastCompileTime())
                        .updateTime(r.getUpdateTime())
                        .isTop(r.getIsTop())
                        .build())
                .toList();

        return PageResult.of(resumePage, voList);
    }

    @Override
    public ResumeDetailVO getResumeDetail(Long id, Long userId) {
        Resume resume = getOwnedResume(id, userId);

        String templateName = null;
        if (resume.getTemplateId() != null) {
            Template template = templateRepository.getById(resume.getTemplateId());
            if (template != null) {
                templateName = template.getName();
            }
        }

        List<ContentVO> contentList = resumeContentRepository.lambdaQuery()
                .eq(ResumeContent::getResumeId, id)
                .eq(ResumeContent::getIsDeleted, 0)
                .orderByAsc(ResumeContent::getSortOrder)
                .orderByAsc(ResumeContent::getId)
                .list()
                .stream()
                .map(c -> {
                    ModuleDocuments.validate(c.getModuleType(), c.getModuleData());
                    return ContentVO.builder()
                            .id(c.getId())
                            .moduleType(c.getModuleType().getCode())
                            .moduleData(c.getModuleData())
                            .sortOrder(c.getSortOrder())
                            .version(c.getVersion())
                            .build();
                })
                .toList();

        return ResumeDetailVO.builder()
                .id(resume.getId())
                .jobId(resume.getJobId())
                .userId(resume.getUserId())
                .title(resume.getTitle())
                .language(resume.getLanguage())
                .lastCompileTime(resume.getLastCompileTime())
                .targetJob(resume.getTargetJob())
                .industry(resume.getIndustry())
                .templateId(resume.getTemplateId())
                .templateName(templateName)
                .createTime(resume.getCreateTime())
                .updateTime(resume.getUpdateTime())
                .version(resume.getVersion())
                .content(contentList)
                .build();
    }

    @Override
    @Transactional
    public VersionVO updateResume(Long id, Long userId, ResumeUpdateDTO dto) {
        if (dto == null || dto.getVersion() == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "缺少简历版本基线，请刷新后重试");
        }
        readGuard.writable(id, userId);
        Resume resume = getLockedOwnedResume(id, userId);
        long currentVersion = resume.getVersion() == null ? 1L : resume.getVersion();
        if (!Objects.equals(currentVersion, dto.getVersion())) {
            throw new BaseException(ErrorCode.CONFLICT, "这份简历已在其他窗口更新，请刷新后再保存");
        }

        if (dto.getTitle() != null) {
            String trimmed = dto.getTitle().trim();
            if (trimmed.isEmpty() || trimmed.length() > 100) {
                throw new BaseException(ErrorCode.INVALID_ARGUMENT, "简历名称须为 1 至 100 个字符");
            }
            resume.setTitle(trimmed);
        }
        if (dto.getTemplateId() != null) {
            Template target = templateRepository.getById(dto.getTemplateId());
            if (target == null || target.getIsDeleted() != 0) {
                throw new BaseException(ErrorCode.NOT_FOUND, "模板不存在");
            }
            resume.setTemplateId(dto.getTemplateId());
        }
        if (dto.getTargetJob() != null) {
            resume.setTargetJob(dto.getTargetJob());
        }
        if (dto.getIndustry() != null) {
            resume.setIndustry(dto.getIndustry());
        }
        if (dto.getLanguage() != null) {
            if (!SUPPORTED_LANGUAGES.contains(dto.getLanguage())) {
                throw new BaseException(ErrorCode.INVALID_ARGUMENT, "不支持的简历语言");
            }
            resume.setLanguage(dto.getLanguage());
        }
        resume.setVersion(currentVersion + 1L);
        resume.setUpdateTime(LocalDateTime.now());
        resumeRepository.updateById(resume);
        return new VersionVO(resume.getVersion(), null);
    }

    @Override
    @Transactional
    public void deleteResume(Long id, Long userId) {
        readGuard.writable(id, userId);
        getOwnedResume(id, userId);
        conversations.clear(id, userId);
        resumeRepository.removeById(id);
        resumeContentRepository.lambdaUpdate()
                .eq(ResumeContent::getResumeId, id)
                .eq(ResumeContent::getIsDeleted, 0)
                .set(ResumeContent::getIsDeleted, (byte) 1)
                .update();
    }

    @Override
    @Transactional
    public Long duplicateResume(Long sourceId, Long userId, Long targetJobId, String idempotencyKey) {
        return idempotency.execute(userId, idempotencyKey,
                Arrays.asList("resume:duplicate", sourceId, targetJobId),
                () -> {
                    if (targetJobId != null) {
                        jobService.lockJob(userId, targetJobId, true);
                    }
                    Resume source = getOwnedResume(sourceId, userId);
                    List<ResumeContent> sourceContent = resumeContentRepository.lambdaQuery()
                            .eq(ResumeContent::getResumeId, sourceId)
                            .eq(ResumeContent::getIsDeleted, 0)
                            .orderByAsc(ResumeContent::getSortOrder)
                            .orderByAsc(ResumeContent::getId)
                            .list();
                    sourceContent.forEach(c -> ModuleDocuments.validate(c.getModuleType(), c.getModuleData()));

                    LocalDateTime now = LocalDateTime.now();
                    String baseTitle = source.getTitle() == null || source.getTitle().isBlank()
                            ? "未命名简历"
                            : source.getTitle().trim();
                    int maxBaseLen = 100 - COPY_SUFFIX.length();
                    String copyTitle = baseTitle.substring(0, Math.min(baseTitle.length(), maxBaseLen)) + COPY_SUFFIX;

                    // 简历库复制（targetJobId == null）强制生成未关联副本；岗位库复制显式绑定至目标岗位。
                    Resume copy = Resume.builder()
                            .userId(userId)
                            .jobId(targetJobId)
                            .title(copyTitle)
                            .language(source.getLanguage())
                            .lastCompileTime(now)
                            .targetJob(source.getTargetJob())
                            .industry(source.getIndustry())
                            .templateId(source.getTemplateId())
                            .createTime(now)
                            .updateTime(now)
                            .version(1L)
                            .isTop((byte) 0)
                            .isDeleted((byte) 0)
                            .build();
                    resumeRepository.save(copy);

                    for (ResumeContent c : sourceContent) {
                        resumeContentRepository.save(ResumeContent.builder()
                                .resumeId(copy.getId())
                                .moduleType(c.getModuleType())
                                .moduleData(deepCopyMap(c.getModuleData()))
                                .sortOrder(c.getSortOrder())
                                .version(1L)
                                .isDeleted((byte) 0)
                                .build());
                    }
                    return copy.getId();
                });
    }

    @Override
    @Transactional
    public void setTopResume(Long id, Long userId, Boolean isTop) {
        readGuard.writable(id, userId);
        Resume resume = getOwnedResume(id, userId);
        boolean top = Boolean.TRUE.equals(isTop);
        // 置顶仅调整简历库排序权重，不刷新 update_time，避免污染首页「最近简历」排序。
        resumeRepository.lambdaUpdate()
                .eq(Resume::getId, resume.getId())
                .eq(Resume::getUserId, userId)
                .set(Resume::getIsTop, top ? (byte) 1 : (byte) 0)
                .update();
    }

    private Long resolveJobId(Long queryJobId, Long bodyJobId) {
        if (queryJobId != null && bodyJobId != null && !Objects.equals(queryJobId, bodyJobId)) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "关联岗位参数冲突");
        }
        return queryJobId != null ? queryJobId : bodyJobId;
    }

    private Map<String, Object> deepCopyMap(Map<String, Object> source) {
        if (source == null || source.isEmpty()) {
            return new LinkedHashMap<>();
        }
        return objectMapper.convertValue(source, MAP_TYPE);
    }

    private Resume getOwnedResume(Long id, Long userId) {
        Resume resume = resumeRepository.getById(id);
        if (resume == null || !resume.getUserId().equals(userId)) {
            throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        }
        return resume;
    }

    private Resume getLockedOwnedResume(Long id, Long userId) {
        Resume resume = resumeRepository.lambdaQuery()
                .eq(Resume::getId, id)
                .eq(Resume::getIsDeleted, 0)
                .last("FOR UPDATE")
                .one();
        if (resume == null || !Objects.equals(resume.getUserId(), userId)) {
            throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        }
        return resume;
    }
}
