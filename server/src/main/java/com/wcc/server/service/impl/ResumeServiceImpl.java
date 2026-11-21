package com.wcc.server.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.dto.ResumeCreateDTO;
import com.wcc.pojo.dto.ResumeUpdateDTO;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.entity.Template;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.pojo.vo.ContentVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.ResumeDetailVO;
import com.wcc.pojo.vo.ResumeListVO;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.PayOrderService;
import com.wcc.server.service.ResumeService;
import com.wcc.pojo.vo.PrivilegeVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ResumeServiceImpl implements ResumeService {

    private final ResumeRepository resumeRepository;
    private final ResumeContentRepository resumeContentRepository;
    private final TemplateRepository templateRepository;
    private final PayOrderService payOrderService;

    private static final String COPY_SUFFIX = "（副本）";

    @Override
    @Transactional
    public Long createResume(Long userId, ResumeCreateDTO dto) {
        if (dto.getTitle() == null || dto.getTitle().isBlank()) {
            throw new BaseException("简历标题不能为空", 4001);
        }
        if (dto.getTemplateId() == null) {
            throw new BaseException("请选择简历模板", 4001);
        }
        Template template = templateRepository.getById(dto.getTemplateId());
        if (template == null) {
            throw new BaseException("模板不存在", 404);
        }
        checkTemplateAccess(userId, template);

        LocalDateTime now = LocalDateTime.now();
        Resume resume = Resume.builder()
                .userId(userId)
                .title(dto.getTitle())
                .templateId(dto.getTemplateId())
                .targetJob(dto.getTargetJob())
                .industry(dto.getIndustry())
                .language("zh-CN")
                .lastCompileTime(now)
                .createTime(now)
                .updateTime(now)
                .createUser(userId)
                .updateUser(userId)
                .isDeleted((byte) 0)
                .build();
        resumeRepository.save(resume);

        // 自动初始化 5 个空模块，供编辑器直接使用
        initEmptyModules(resume.getId());

        return resume.getId();
    }

    @Override
    public PageResult<ResumeListVO> listResumes(Long userId, int page, int size) {
        IPage<Resume> resumePage = resumeRepository.lambdaQuery()
                .eq(Resume::getUserId, userId)
                .orderByDesc(Resume::getIsTop)
                .orderByDesc(Resume::getUpdateTime)
                .page(new Page<>(page, size));

        // 批量取模板名，避免 N+1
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
                .orderByAsc(ResumeContent::getSortOrder)
                .list()
                .stream()
                .map(c -> ContentVO.builder()
                        .moduleType(c.getModuleType().getCode())
                        .moduleData(c.getModuleData())
                        .sortOrder(c.getSortOrder())
                        .build())
                .toList();

        return ResumeDetailVO.builder()
                .id(resume.getId())
                .userId(resume.getUserId())
                .title(resume.getTitle())
                .language(resume.getLanguage())
                .lastCompileTime(resume.getLastCompileTime())
                .targetJob(resume.getTargetJob())
                .industry(resume.getIndustry())
                .highestEdu(resume.getHighestEdu())
                .collegeName(resume.getCollegeName())
                .workYears(resume.getWorkYears())
                .currentTitle(resume.getCurrentTitle())
                .templateId(resume.getTemplateId())
                .templateName(templateName)
                .createTime(resume.getCreateTime())
                .updateTime(resume.getUpdateTime())
                .content(contentList)
                .build();
    }

    @Override
    public void updateResume(Long id, Long userId, ResumeUpdateDTO dto) {
        Resume resume = getOwnedResume(id, userId);

        if (dto.getTitle() != null) {
            if (dto.getTitle().isBlank() || dto.getTitle().trim().length() > 100) {
                throw new BaseException("简历名称须为 1 至 100 个字符", 4001);
            }
            resume.setTitle(dto.getTitle().trim());
        }
        if (dto.getTemplateId() != null) {
            Template target = templateRepository.getById(dto.getTemplateId());
            if (target == null) {
                throw new BaseException("模板不存在", 404);
            }
            checkTemplateAccess(userId, target);
            resume.setTemplateId(dto.getTemplateId());
        }
        if (dto.getTargetJob() != null) {
            resume.setTargetJob(dto.getTargetJob());
        }
        if (dto.getIndustry() != null) {
            resume.setIndustry(dto.getIndustry());
        }
        if (dto.getLanguage() != null) {
            resume.setLanguage(dto.getLanguage());
        }
        resume.setUpdateTime(LocalDateTime.now());
        resume.setUpdateUser(userId);
        resumeRepository.updateById(resume);
    }

    @Override
    public void deleteResume(Long id, Long userId) {
        getOwnedResume(id, userId);
        // 逻辑删除简历（MyBatis-Plus 自动转 UPDATE is_deleted=1）
        resumeRepository.removeById(id);
        // 同时软删其内容模块
        resumeContentRepository.lambdaUpdate()
                .eq(ResumeContent::getResumeId, id)
                .set(ResumeContent::getIsDeleted, (byte) 1)
                .update();
    }

    @Override
    @Transactional
    public Long duplicateResume(Long id, Long userId) {
        Resume source = getOwnedResume(id, userId);

        LocalDateTime now = LocalDateTime.now();
        Resume copy = Resume.builder()
                .userId(userId)
                .title(source.getTitle() + COPY_SUFFIX)
                .customStyleJson(source.getCustomStyleJson())
                .language(source.getLanguage())
                .lastCompileTime(now)
                .targetJob(source.getTargetJob())
                .industry(source.getIndustry())
                .highestEdu(source.getHighestEdu())
                .collegeName(source.getCollegeName())
                .workYears(source.getWorkYears())
                .currentTitle(source.getCurrentTitle())
                .templateId(source.getTemplateId())
                .createTime(now)
                .updateTime(now)
                .createUser(userId)
                .updateUser(userId)
                .isDeleted((byte) 0)
                .build();
        resumeRepository.save(copy);

        // 深拷贝全部内容模块
        resumeContentRepository.lambdaQuery()
                .eq(ResumeContent::getResumeId, id)
                .list()
                .forEach(c -> resumeContentRepository.save(ResumeContent.builder()
                        .resumeId(copy.getId())
                        .moduleType(c.getModuleType())
                        .moduleData(new HashMap<>(c.getModuleData() == null ? Map.of() : c.getModuleData()))
                        .sortOrder(c.getSortOrder())
                        .isDeleted((byte) 0)
                        .build()));

        return copy.getId();
    }

    @Override
    public void setTopResume(Long id, Long userId, Boolean isTop) {
        Resume resume = getOwnedResume(id, userId);
        boolean top = Boolean.TRUE.equals(isTop);

        if (top) {
            // 置顶是 VIP 专属权益：校验权益 isTopResume
            PrivilegeVO privilege = payOrderService.getMyPrivilege(userId);
            if (!Boolean.TRUE.equals(privilege.getIsVip()) || !Boolean.TRUE.equals(privilege.getIsTopResume())) {
                throw new BaseException("简历置顶为会员专属权益，请先开通对应套餐", 4001);
            }
        }

        resume.setIsTop(top ? (byte) 1 : (byte) 0);
        resume.setUpdateTime(LocalDateTime.now());
        resume.setUpdateUser(userId);
        resumeRepository.updateById(resume);
    }

    // ==================== 内部方法 ====================

    /**
     * 校验模板访问权限：premium 模板需 VIP 权益 templateAccess=all
     */
    private void checkTemplateAccess(Long userId, Template template) {
        if (template.getIsPremium() != 1) {
            return; // 免费模板人人可用
        }
        PrivilegeVO privilege = payOrderService.getMyPrivilege(userId);
        if (!"all".equals(privilege.getTemplateAccess())) {
            throw new BaseException("该模板为 VIP 专属模板，请升级会员解锁全部模板", 4001);
        }
    }

    /**
     * 校验简历归属，返回归属当前用户的简历；否则抛 404
     */
    private Resume getOwnedResume(Long id, Long userId) {
        Resume resume = resumeRepository.getById(id);
        if (resume == null || !resume.getUserId().equals(userId)) {
            throw new BaseException("简历不存在", 404);
        }
        return resume;
    }

    /**
     * 初始化简历内容模块，sortOrder 从 1 递增
     */
    private void initEmptyModules(Long resumeId) {
        int sort = 1;
        for (ModuleTypeEnum type : ModuleTypeEnum.values()) {
            Map<String, Object> data = new HashMap<>();
            if (type == ModuleTypeEnum.BASIC) {
                data.put("intent", new HashMap<>(Map.of("status", "", "city", "", "position", "", "salary", "")));
            } else if (type == ModuleTypeEnum.EDU) {
                data.put("honors", "");
            }
            // 列表类模块预置空 items，方便前端直接 push
            if (type == ModuleTypeEnum.WORK || type == ModuleTypeEnum.EDU
                    || type == ModuleTypeEnum.PROJECT || type == ModuleTypeEnum.SKILL
                    || type == ModuleTypeEnum.CUSTOM) {
                data.put("items", new ArrayList<>());
            }
            resumeContentRepository.save(ResumeContent.builder()
                    .resumeId(resumeId)
                    .moduleType(type)
                    .moduleData(data)
                    .sortOrder(sort++)
                    .isDeleted((byte) 0)
                    .build());
        }
    }
}
