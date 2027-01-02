package com.wcc.server.service.impl;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.ProfileItem;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.entity.Template;
import com.wcc.pojo.enums.ModuleTypeEnum;
import com.wcc.pojo.enums.ProfileCategoryEnum;
import com.wcc.pojo.vo.ContentCreateVO;
import com.wcc.pojo.vo.ContentVO;
import com.wcc.pojo.vo.VersionVO;
import com.wcc.server.repository.ProfileItemRepository;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.ResumeContentService;
import com.wcc.server.service.ResumeReadService;
import com.wcc.server.utils.ModuleDocuments;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 正式简历内容模块服务（路线 B 九大标准模块 + CUSTOM）。
 * 新建简历一次性从基础简历 profile_item(info) 带入个人信息，后续两端彻底独立、不反向回写；
 * 九大内置标准模块禁止删除，仅允许增删自定义模块 CUSTOM。
 */
@Service
@RequiredArgsConstructor
public class ResumeContentServiceImpl implements ResumeContentService {

    private final ResumeReadService readGuard;
    private final ResumeRepository resumeRepository;
    private final ResumeContentRepository resumeContentRepository;
    private final TemplateRepository templateRepository;
    private final ProfileItemRepository profileItemRepository;

    private Resume owned(Long id, Long userId) {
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

    private List<ResumeContent> activeRows(Long resumeId) {
        return resumeContentRepository.lambdaQuery()
                .eq(ResumeContent::getResumeId, resumeId)
                .eq(ResumeContent::getIsDeleted, 0)
                .orderByAsc(ResumeContent::getSortOrder)
                .orderByAsc(ResumeContent::getId)
                .list();
    }

    private ResumeContent ownedRecord(Long resumeId, Long contentId) {
        ResumeContent content = resumeContentRepository.getById(contentId);
        if (content == null || content.getIsDeleted() != 0 || !Objects.equals(content.getResumeId(), resumeId)) {
            throw new BaseException(ErrorCode.NOT_FOUND, "模块不存在");
        }
        return content;
    }

    private void touch(Resume resume) {
        LocalDateTime now = LocalDateTime.now();
        resume.setUpdateTime(now);
        resume.setLastCompileTime(now);
        resumeRepository.updateById(resume);
    }

    private long bumpResumeVersion(Resume resume) {
        long next = currentVersion(resume.getVersion()) + 1L;
        resume.setVersion(next);
        touch(resume);
        return next;
    }

    private void requireResumeVersion(Resume resume, Long expectedVersion) {
        if (expectedVersion == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "缺少简历版本基线，请刷新后重试");
        }
        if (!Objects.equals(currentVersion(resume.getVersion()), expectedVersion)) {
            throw new BaseException(ErrorCode.CONFLICT, "这份简历已在其他窗口更新，请刷新后再保存");
        }
    }

    private void requireContentVersion(ResumeContent content, Long expectedVersion) {
        if (expectedVersion == null) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "缺少模块版本基线，请刷新后重试");
        }
        if (!Objects.equals(currentVersion(content.getVersion()), expectedVersion)) {
            throw new BaseException(ErrorCode.CONFLICT, "该模块已在其他窗口更新，请刷新后再保存");
        }
    }

    private static long currentVersion(Long version) {
        return version == null ? 1L : version;
    }

    private Map<String, Object> sanitizeCustom(Map<String, Object> data) {
        ModuleDocuments.validate(ModuleTypeEnum.CUSTOM, data);
        if (data == null || !(data.get("title") instanceof String title) || title.trim().isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模块名称不能为空");
        }
        String cleanTitle = title.trim();
        if (cleanTitle.length() > 50) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模块名称不能超过 50 个字符");
        }
        Object rawContent = data.getOrDefault("content", "");
        if (!(rawContent instanceof String contentStr)) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模块内容格式错误");
        }
        Map<String, Object> sanitized = new LinkedHashMap<>();
        sanitized.put("title", cleanTitle);
        sanitized.put("content", contentStr);
        return sanitized;
    }

    private ContentVO toVo(ResumeContent content) {
        return ContentVO.builder()
                .id(content.getId())
                .moduleType(content.getModuleType().getCode())
                .moduleData(content.getModuleData())
                .sortOrder(content.getSortOrder())
                .version(content.getVersion())
                .build();
    }

    private ModuleTypeEnum resolveModuleType(Integer code) {
        int resolved = code == null ? ModuleTypeEnum.CUSTOM.getCode() : code;
        return Arrays.stream(ModuleTypeEnum.values())
                .filter(type -> type.getCode().equals(resolved))
                .findFirst()
                .orElseThrow(() -> new BaseException(ErrorCode.INVALID_ARGUMENT, "不支持的模块类型"));
    }

    @Override
    @Transactional
    public ContentCreateVO createModule(
            Long id, Long userId, Integer code, Map<String, Object> data, Long expectedResumeVersion) {
        readGuard.writable(id, userId);
        Resume resume = owned(id, userId);
        requireResumeVersion(resume, expectedResumeVersion);

        List<ResumeContent> existing = activeRows(id);
        ModuleTypeEnum kind = resolveModuleType(code);

        if (kind == ModuleTypeEnum.BASIC
                || (kind != ModuleTypeEnum.CUSTOM && existing.stream().anyMatch(x -> x.getModuleType() == kind))) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "该内置模块已存在");
        }

        int nextOrder = existing.stream()
                .map(ResumeContent::getSortOrder)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0) + 10;

        Map<String, Object> initial = kind == ModuleTypeEnum.CUSTOM
                ? sanitizeCustom(data)
                : new LinkedHashMap<>(Map.of("items", List.of()));

        ResumeContent created = ResumeContent.builder()
                .resumeId(id)
                .moduleType(kind)
                .moduleData(initial)
                .sortOrder(nextOrder)
                .version(1L)
                .isDeleted((byte) 0)
                .build();
        resumeContentRepository.save(created);
        long nextResumeVersion = bumpResumeVersion(resume);
        return new ContentCreateVO(toVo(created), nextResumeVersion);
    }

    @Override
    @Transactional
    public VersionVO updateModule(
            Long id, Long userId, Long contentId, Map<String, Object> data, Long expectedContentVersion) {
        readGuard.writable(id, userId);
        Resume resume = owned(id, userId);
        ResumeContent content = ownedRecord(id, contentId);
        requireContentVersion(content, expectedContentVersion);
        ModuleDocuments.validate(content.getModuleType(), data);

        Map<String, Object> nextData = content.getModuleType() == ModuleTypeEnum.CUSTOM
                ? sanitizeCustom(data)
                : new LinkedHashMap<>(data);
        long nextContentVersion = currentVersion(content.getVersion()) + 1L;
        content.setModuleData(nextData);
        content.setVersion(nextContentVersion);
        resumeContentRepository.updateById(content);
        // 双层乐观锁：单模块内容保存只递增 resume_content.version，不递增 resume.version，避免同页多模块互撞 409。
        touch(resume);
        return new VersionVO(currentVersion(resume.getVersion()), nextContentVersion);
    }

    @Override
    @Transactional
    public VersionVO deleteModule(Long id, Long userId, Long contentId, Long expectedResumeVersion) {
        readGuard.writable(id, userId);
        Resume resume = owned(id, userId);
        requireResumeVersion(resume, expectedResumeVersion);

        ResumeContent content = ownedRecord(id, contentId);
        if (content.getModuleType() != ModuleTypeEnum.CUSTOM) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "内置标准模块不可删除；内容为空时不会在简历中显示");
        }
        content.setIsDeleted((byte) 1);
        content.setVersion(currentVersion(content.getVersion()) + 1L);
        resumeContentRepository.updateById(content);
        long nextResumeVersion = bumpResumeVersion(resume);
        return new VersionVO(nextResumeVersion, null);
    }

    @Override
    @Transactional
    public VersionVO reorder(Long id, Long userId, List<Long> ids, Long expectedResumeVersion) {
        readGuard.writable(id, userId);
        Resume resume = owned(id, userId);
        requireResumeVersion(resume, expectedResumeVersion);

        List<ResumeContent> movable = activeRows(id).stream()
                .filter(c -> c.getModuleType() != ModuleTypeEnum.BASIC)
                .toList();
        Set<Long> expected = new HashSet<>();
        movable.forEach(c -> expected.add(c.getId()));
        if (ids == null || ids.size() != expected.size()
                || new HashSet<>(ids).size() != ids.size()
                || !expected.equals(new HashSet<>(ids))) {
            throw new BaseException(ErrorCode.CONFLICT, "模块列表已变化，请刷新后重试");
        }
        Map<Long, ResumeContent> byId = new HashMap<>();
        movable.forEach(c -> byId.put(c.getId(), c));
        for (int i = 0; i < ids.size(); i++) {
            ResumeContent target = byId.get(ids.get(i));
            target.setSortOrder((i + 1) * 10);
            resumeContentRepository.updateById(target);
        }
        long nextResumeVersion = bumpResumeVersion(resume);
        return new VersionVO(nextResumeVersion, null);
    }

    /**
     * 仅供新建简历事务初始化：
     * 1) 从基础简历 profile_item(info) 一次性复制姓名、城市、电话、邮箱至 BASIC（缺失留空）；
     * 2) 按模板 sectionOrder 顺序（兜底 ModuleTypeEnum.contentModuleCodes）创建其余 8 个标准空模块。
     */
    @Override
    @Transactional
    public void initialize(Long id, Long userId) {
        Resume resume = owned(id, userId);
        if (!activeRows(id).isEmpty()) {
            return;
        }

        Map<String, Object> basicData = buildInitialBasicData(userId);
        resumeContentRepository.save(ResumeContent.builder()
                .resumeId(id)
                .moduleType(ModuleTypeEnum.BASIC)
                .moduleData(basicData)
                .sortOrder(0)
                .version(1L)
                .isDeleted((byte) 0)
                .build());

        Template template = resume.getTemplateId() == null
                ? null
                : templateRepository.getById(resume.getTemplateId());
        List<ModuleTypeEnum> orderedStandardModules = resolveStandardContentOrder(template);

        for (int i = 0; i < orderedStandardModules.size(); i++) {
            ModuleTypeEnum type = orderedStandardModules.get(i);
            resumeContentRepository.save(ResumeContent.builder()
                    .resumeId(id)
                    .moduleType(type)
                    .moduleData(new LinkedHashMap<>(Map.of("items", List.of())))
                    .sortOrder((i + 1) * 10)
                    .version(1L)
                    .isDeleted((byte) 0)
                    .build());
        }
    }

    private Map<String, Object> buildInitialBasicData(Long userId) {
        ProfileItem infoItem = profileItemRepository.lambdaQuery()
                .eq(ProfileItem::getUserId, userId)
                .eq(ProfileItem::getItemType, ProfileCategoryEnum.INFO.getKey())
                .orderByAsc(ProfileItem::getId)
                .last("LIMIT 1")
                .one();
        Map<String, Object> src = infoItem != null && infoItem.getItemData() != null
                ? infoItem.getItemData()
                : Map.of();

        Map<String, Object> intent = new LinkedHashMap<>();
        intent.put("status", "");
        intent.put("city", "");
        intent.put("position", "");
        intent.put("salary", "");

        Map<String, Object> basic = new LinkedHashMap<>();
        basic.put("name", readString(src, "name"));
        basic.put("city", readString(src, "city"));
        basic.put("phone", readString(src, "phone"));
        basic.put("email", readString(src, "email"));
        basic.put("photoUrl", "");
        basic.put("headerHidden", false);
        basic.put("intent", intent);
        basic.put("presentation", new LinkedHashMap<>());
        return basic;
    }

    private String readString(Map<String, Object> map, String key) {
        Object val = map.get(key);
        return val instanceof String s ? s.trim() : "";
    }

    private List<ModuleTypeEnum> resolveStandardContentOrder(Template template) {
        Map<Integer, ModuleTypeEnum> standardByCode = new LinkedHashMap<>();
        for (Integer code : ModuleTypeEnum.contentModuleCodes()) {
            ModuleTypeEnum type = resolveModuleType(code);
            if (type != ModuleTypeEnum.CUSTOM) {
                standardByCode.put(code, type);
            }
        }

        LinkedHashSet<ModuleTypeEnum> ordered = new LinkedHashSet<>();
        List<Integer> templateOrder = template != null
                && template.getConfigJson() != null
                && template.getConfigJson().getSectionOrder() != null
                ? template.getConfigJson().getSectionOrder()
                : List.of();
        for (Integer code : templateOrder) {
            ModuleTypeEnum type = standardByCode.get(code);
            if (type != null) {
                ordered.add(type);
            }
        }
        ordered.addAll(standardByCode.values());
        return new ArrayList<>(ordered);
    }
}
