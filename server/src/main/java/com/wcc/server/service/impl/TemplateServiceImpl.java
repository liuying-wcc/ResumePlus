package com.wcc.server.service.impl;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.Template;
import com.wcc.pojo.vo.TemplateDetailVO;
import com.wcc.pojo.vo.TemplateVO;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.TemplateService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.time.LocalDateTime;
import com.wcc.pojo.dto.TemplateDTO;
import com.wcc.pojo.entity.Resume;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.service.TemplateConfigService;

@Service
@RequiredArgsConstructor
public class TemplateServiceImpl implements TemplateService {

    private final TemplateConfigService templateConfigService;
    private final ResumeRepository resumes;
    private final TemplateRepository templateRepository;

    @Override
    public List<TemplateVO> listPublicTemplates() {
        return templateRepository.lambdaQuery()
                .eq(Template::getIsDeleted, (byte) 0)
                .orderByAsc(Template::getCreateTime)
                .list()
                .stream()
                .map(this::toVO)
                .toList();
    }

    @Override
    public TemplateDetailVO getTemplateDetail(Long id) {
        Template t = templateRepository.getById(id);
        if (t == null || t.getIsDeleted() != 0) {
            throw new BaseException(ErrorCode.NOT_FOUND, "模板不存在");
        }
        return TemplateDetailVO.builder()
                .id(t.getId())
                .name(t.getName())
                .thumbnail(t.getThumbnail())
                .category(t.getCategory())
                .configJson(t.getConfigJson())
                .build();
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
    @Override
    public Long createTemplate(Long userId, TemplateDTO dto) {
        if (dto.getName() == null || dto.getName().isBlank()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "模板名称不能为空");
        }
        LocalDateTime now = LocalDateTime.now();
        Template t = Template.builder()
                .name(dto.getName())
                .thumbnail(dto.getThumbnail())
                .category(dto.getCategory())
                .configJson(templateConfigService.normalize(dto.getConfigJson()))
                .createTime(now)
                .updateTime(now)
                .createUser(userId)
                .updateUser(userId)
                .isDeleted((byte) 0)
                .build();
        templateRepository.save(t);
        return t.getId();
    }

    @Override
    public void updateTemplate(Long id, Long userId, TemplateDTO dto) {
        Template t = getTemplateOrThrow(id);
        if (dto.getName() != null && !dto.getName().isBlank()) t.setName(dto.getName());
        if (dto.getThumbnail() != null) t.setThumbnail(dto.getThumbnail());
        if (dto.getCategory() != null) t.setCategory(dto.getCategory());
        if (dto.getConfigJson() != null) t.setConfigJson(templateConfigService.normalize(dto.getConfigJson()));
        t.setUpdateTime(LocalDateTime.now());
        t.setUpdateUser(userId);
        templateRepository.updateById(t);
    }

    @Override
    public void deleteTemplate(Long id) {
        getTemplateOrThrow(id);
        if (resumes.lambdaQuery().eq(Resume::getTemplateId, id).eq(Resume::getIsDeleted, 0).count() > 0) {
            throw new BaseException(ErrorCode.CONFLICT, "仍有简历使用此模板");
        }
        templateRepository.removeById(id);
    }

    private Template getTemplateOrThrow(Long id) {
        Template t = templateRepository.getById(id);
        if (t == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "模板不存在");
        }
        return t;
    }

}
