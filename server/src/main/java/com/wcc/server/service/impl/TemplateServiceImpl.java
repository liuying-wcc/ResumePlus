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

@Service
@RequiredArgsConstructor
public class TemplateServiceImpl implements TemplateService {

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
        if (t == null) {
            throw new BaseException(ErrorCode.NOT_FOUND, "模板不存在");
        }
        return TemplateDetailVO.builder()
                .id(t.getId())
                .name(t.getName())
                .thumbnail(t.getThumbnail())
                .category(t.getCategory())
                .isPremium(t.getIsPremium() == 1)
                .configJson(t.getConfigJson())
                .build();
    }

    private TemplateVO toVO(Template t) {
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
