package com.wcc.server.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.dto.TemplateDTO;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.Template;
import com.wcc.pojo.vo.TemplateDetailVO;
import com.wcc.pojo.vo.TemplateVO;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.TemplateConfigService;
import com.wcc.server.service.TemplateService;
import com.wcc.server.utils.RedisKeys;
import com.wcc.server.utils.RedisPolicy;
import com.wcc.server.utils.RedisUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TemplateServiceImpl implements TemplateService {

    private static final TypeReference<List<TemplateVO>> TEMPLATE_LIST_TYPE = new TypeReference<>() {};
    private static final TypeReference<TemplateDetailVO> TEMPLATE_DETAIL_TYPE = new TypeReference<>() {};

    private final TemplateConfigService templateConfigService;
    private final ResumeRepository resumes;
    private final TemplateRepository templateRepository;
    private final RedisUtils redisUtils;

    @Override
    public List<TemplateVO> listPublicTemplates() {
        List<TemplateVO> list = redisUtils.getOrLoad(
                RedisKeys.CACHE_TEMPLATES_LIST,
                RedisKeys.cacheLock("templates-list"),
                TEMPLATE_LIST_TYPE,
                RedisPolicy.CACHE_TEMPLATES_TTL,
                () -> templateRepository.lambdaQuery()
                        .eq(Template::getIsDeleted, (byte) 0)
                        .orderByAsc(Template::getCreateTime)
                        .orderByAsc(Template::getId)
                        .list()
                        .stream()
                        .map(this::toVO)
                        .toList()
        );
        return list == null ? List.of() : list;
    }

    @Override
    public TemplateDetailVO getTemplateDetail(Long id) {
        if (id == null || id <= 0) {
            throw new BaseException(ErrorCode.NOT_FOUND, "模板不存在");
        }
        TemplateDetailVO detail = redisUtils.getOrLoad(
                RedisKeys.cacheTemplate(id),
                RedisKeys.cacheLock("template-" + id),
                TEMPLATE_DETAIL_TYPE,
                RedisPolicy.CACHE_TEMPLATES_TTL,
                () -> {
                    Template t = templateRepository.getById(id);
                    if (t == null || t.getIsDeleted() != 0) {
                        return null;
                    }
                    return TemplateDetailVO.builder()
                            .id(t.getId())
                            .name(t.getName())
                            .thumbnail(t.getThumbnail())
                            .category(t.getCategory())
                            .configJson(t.getConfigJson())
                            .build();
                }
        );
        if (detail == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "模板不存在");
        }
        return detail;
    }

    @Override
    @Transactional
    public Long createTemplate(Long userId, TemplateDTO dto) {
        String name = normalizeName(dto.getName());
        String category = normalizeCategory(dto.getCategory());
        LocalDateTime now = LocalDateTime.now();
        Template t = Template.builder()
                .name(name)
                .thumbnail(normalizeThumbnail(dto.getThumbnail()))
                .category(category)
                .configJson(templateConfigService.normalize(dto.getConfigJson()))
                .createTime(now)
                .updateTime(now)
                .isDeleted((byte) 0)
                .build();
        templateRepository.save(t);
        redisUtils.evictAfterCommit(RedisKeys.CACHE_TEMPLATES_LIST, RedisKeys.cacheTemplate(t.getId()));
        return t.getId();
    }

    @Override
    @Transactional
    public void updateTemplate(Long id, Long userId, TemplateDTO dto) {
        Template t = getTemplateOrThrow(id);
        if (dto.getName() != null) {
            t.setName(normalizeName(dto.getName()));
        }
        if (dto.getThumbnail() != null) {
            t.setThumbnail(normalizeThumbnail(dto.getThumbnail()));
        }
        if (dto.getCategory() != null) {
            t.setCategory(normalizeCategory(dto.getCategory()));
        }
        if (dto.getConfigJson() != null) {
            t.setConfigJson(templateConfigService.normalize(dto.getConfigJson()));
        }
        t.setUpdateTime(LocalDateTime.now());
        templateRepository.updateById(t);
        redisUtils.evictAfterCommit(RedisKeys.CACHE_TEMPLATES_LIST, RedisKeys.cacheTemplate(id));
    }

    @Override
    @Transactional
    public void deleteTemplate(Long id) {
        getTemplateOrThrow(id);
        if (resumes.lambdaQuery().eq(Resume::getTemplateId, id).eq(Resume::getIsDeleted, 0).count() > 0) {
            throw new BaseException(ErrorCode.CONFLICT, "仍有简历使用此模板");
        }
        templateRepository.removeById(id);
        redisUtils.evictAfterCommit(RedisKeys.CACHE_TEMPLATES_LIST, RedisKeys.cacheTemplate(id));
    }

    private Template getTemplateOrThrow(Long id) {
        if (id == null || id <= 0) {
            throw new BaseException(ErrorCode.NOT_FOUND, "模板不存在");
        }
        Template t = templateRepository.getById(id);
        if (t == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "模板不存在");
        }
        return t;
    }

    private TemplateVO toVO(Template t) {
        return TemplateVO.builder()
                .id(t.getId())
                .name(t.getName())
                .thumbnail(t.getThumbnail())
                .category(t.getCategory())
                .configJson(t.getConfigJson())
                .build();
    }

    private static String normalizeName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty() || name.length() > 50) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模板名称须为 1 至 50 个字符");
        }
        return name;
    }

    private static String normalizeCategory(String raw) {
        String category = raw == null ? "" : raw.trim();
        if (category.length() > 30) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模板分类不能超过 30 个字符");
        }
        return category.isEmpty() ? "通用" : category;
    }

    private static String normalizeThumbnail(String raw) {
        if (raw == null) return "";
        String value = raw.trim();
        if (value.length() > 255) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "缩略图路径过长");
        }
        return value;
    }
}
