package com.wcc.server.service;

import com.wcc.pojo.vo.TemplateDetailVO;
import com.wcc.pojo.vo.TemplateVO;

import java.util.List;
import com.wcc.pojo.dto.TemplateDTO;

public interface TemplateService {

    /**
     * 公开模板列表（未删除的全部模板）
     */
    List<TemplateVO> listPublicTemplates();

    /**
     * 模板详情（含 configJson，编辑器切换模板用）
     */
    TemplateDetailVO getTemplateDetail(Long id);

    Long createTemplate(Long userId, TemplateDTO dto);
    void updateTemplate(Long id, Long userId, TemplateDTO dto);
    void deleteTemplate(Long id);
}
