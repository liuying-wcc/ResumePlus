package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.TemplateDTO;
import com.wcc.pojo.vo.TemplateDetailVO;
import com.wcc.pojo.vo.TemplateVO;
import com.wcc.server.service.TemplateService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 个人设置接口（简历模板维护）
 */
@RestController
@RequestMapping("/applicant/settings")
@RequiredArgsConstructor
public class SettingsController {

    private final TemplateService templates;

    @GetMapping("/templates")
    public Result<List<TemplateVO>> listTemplates() {
        return Result.ok(templates.listPublicTemplates());
    }

    @GetMapping("/templates/{id}")
    public Result<TemplateDetailVO> getTemplate(@PathVariable Long id) {
        return Result.ok(templates.getTemplateDetail(id));
    }

    @PostMapping("/templates")
    public Result<Long> createTemplate(@RequestBody TemplateDTO dto) {
        return Result.ok(templates.createTemplate(UserContext.getUserId(), dto));
    }

    @PutMapping("/templates/{id}")
    public Result<?> updateTemplate(@PathVariable Long id, @RequestBody TemplateDTO dto) {
        templates.updateTemplate(id, UserContext.getUserId(), dto);
        return Result.ok(null);
    }

    @DeleteMapping("/templates/{id}")
    public Result<?> deleteTemplate(@PathVariable Long id) {
        templates.deleteTemplate(id);
        return Result.ok(null);
    }
}
