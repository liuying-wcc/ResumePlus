package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.server.service.ResumeReadService;
import com.wcc.server.service.ResumeService;
import com.wcc.server.service.TemplateService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/cli")
@RequiredArgsConstructor
public class CliController {
    private final ResumeService resumes;
    private final ResumeReadService reads;
    private final TemplateService templates;

    @GetMapping("/doctor")
    public Result<?> doctor() {
        return Result.ok(Map.of("protocol",1,"scope","read"));
    }

    @GetMapping("/resumes")
    public Result<?> list(@RequestParam(defaultValue="1") int page) {
        return Result.ok(resumes.listResumes(UserContext.getUserId(), Math.max(page,1),50));
    }

    @GetMapping("/resumes/{id}")
    public Result<?> detail(@PathVariable long id) {
        return Result.ok(Map.of("id", Long.toString(id),"sections",reads.cliSections(id,UserContext.getUserId())));
    }

    @GetMapping("/templates")
    public Result<?> templates() {
        return Result.ok(templates.listPublicTemplates());
    }
    // TODO(P4) External suggestions require a separately granted write scope and user review.
}
