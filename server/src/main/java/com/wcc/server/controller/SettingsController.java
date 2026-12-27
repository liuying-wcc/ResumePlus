package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.DictDTO;
import com.wcc.pojo.dto.TemplateDTO;
import com.wcc.pojo.entity.SysDictionary;
import com.wcc.pojo.vo.TemplateVO;
import com.wcc.pojo.vo.TemplateDetailVO;
import com.wcc.server.annotation.AuditLog;
import com.wcc.server.service.SysDictionaryService;
import com.wcc.server.service.TemplateService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/applicant/settings")
@RequiredArgsConstructor
public class SettingsController {
    private final TemplateService templates;
    private final SysDictionaryService sysDictionaryService;

    @GetMapping("/templates")
    public Result<List<TemplateVO>> listTemplates() {
        return Result.ok(templates.listPublicTemplates());
    }

    /**
     * 模板详情
     */
    @GetMapping("/templates/{id}")
    public Result<TemplateDetailVO> getTemplate(@PathVariable Long id) {
        return Result.ok(templates.getTemplateDetail(id));
    }

    /**
     * 新增模板
     */
    @PostMapping("/templates")
    public Result<Long> createTemplate(@RequestBody TemplateDTO dto) {
        return Result.ok(templates.createTemplate(UserContext.getUserId(), dto));
    }

    /**
     * 更新模板
     */
    @PutMapping("/templates/{id}")
    public Result<?> updateTemplate(@PathVariable Long id, @RequestBody TemplateDTO dto) {
        templates.updateTemplate(id, UserContext.getUserId(), dto);
        return Result.ok(null);
    }

    /**
     * 删除模板（软删除）
     */
    @DeleteMapping("/templates/{id}")
    public Result<?> deleteTemplate(@PathVariable Long id) {
        templates.deleteTemplate(id);
        return Result.ok(null);
    }

    // ==================== 字典管理 ====================

    /**
     * 字典列表（全部项，含停用）
     */
    @GetMapping("/dicts")
    public Result<List<SysDictionary>> listDicts() {
        return Result.ok(sysDictionaryService.listAll());
    }

    /**
     * 新增字典项
     */
    @PostMapping("/dicts")
    @AuditLog("新增字典项")
    public Result<?> createDict(@RequestBody DictDTO dto) {
        sysDictionaryService.create(dto, UserContext.getUserId());
        return Result.ok(null);
    }

    /**
     * 更新字典项
     */
    @PutMapping("/dicts/{id}")
    @AuditLog("更新字典项")
    public Result<?> updateDict(@PathVariable Long id, @RequestBody DictDTO dto) {
        sysDictionaryService.update(id, dto, UserContext.getUserId());
        return Result.ok(null);
    }

    /**
     * 删除字典项
     */
    @DeleteMapping("/dicts/{id}")
    @AuditLog("删除字典项")
    public Result<?> deleteDict(@PathVariable Long id) {
        sysDictionaryService.delete(id);
        return Result.ok(null);
    }

    private final com.wcc.server.service.CliCredentials credentials;

    @PostMapping("/cli-tokens")
    public Result<String> pair() {
        return Result.ok(credentials.issue(UserContext.getUserId()));
    }

    @GetMapping("/cli-tokens")
    public Result<?> tokens() {
        return Result.ok(credentials.list(UserContext.getUserId()));
    }

    @DeleteMapping("/cli-tokens/{id}")
    public Result<?> revoke(@PathVariable long id) {
        credentials.revoke(UserContext.getUserId(),id);
        return Result.ok(true);
    }
}
