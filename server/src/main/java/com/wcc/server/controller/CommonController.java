package com.wcc.server.controller;

import com.wcc.common.result.Result;
import com.wcc.pojo.vo.DictItemVO;
import com.wcc.pojo.vo.JobDetailVO;
import com.wcc.pojo.vo.JobMarketVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.TemplateDetailVO;
import com.wcc.pojo.vo.TemplateVO;
import com.wcc.server.service.JobService;
import com.wcc.server.service.SysDictionaryService;
import com.wcc.server.service.TemplateService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 公共接口（无需登录）
 */
@RestController
@RequestMapping("/common")
@RequiredArgsConstructor
@Slf4j
public class CommonController {

    private final TemplateService templateService;
    private final JobService jobService;
    private final SysDictionaryService sysDictionaryService;

    /**
     * 公开模板列表（前端选模板用）
     */
    @GetMapping("/templates")
    public Result<List<TemplateVO>> listTemplates() {
        return Result.ok(templateService.listPublicTemplates());
    }

    /**
     * 模板详情（含样式配置，编辑器切换模板用）
     */
    @GetMapping("/templates/{id}")
    public Result<TemplateDetailVO> getTemplateDetail(@PathVariable Long id) {
        return Result.ok(templateService.getTemplateDetail(id));
    }

    /**
     * 职位广场（公开，仅招聘中职位）
     */
    @GetMapping("/jobs")
    public Result<PageResult<JobMarketVO>> listPublicJobs(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(jobService.listPublicJobs(page, size, city, keyword));
    }

    /**
     * 职位详情（公开浏览）
     */
    @GetMapping("/jobs/{id}")
    public Result<JobDetailVO> getPublicJob(@PathVariable Long id) {
        return Result.ok(jobService.getPublicJob(id));
    }

    /**
     * 数据字典（全部类型，按 type 分组；前端渲染下拉选项）
     */
    @GetMapping("/dicts")
    public Result<Map<String, List<DictItemVO>>> listDicts() {
        return Result.ok(sysDictionaryService.getAllDicts());
    }
}
