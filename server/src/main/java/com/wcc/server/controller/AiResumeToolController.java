package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.server.service.ResumeReadService;
import com.wcc.server.service.ResumeVersions;
import com.wcc.server.service.ResumePatch;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class AiResumeToolController {
    private final ResumeReadService service;
    private final ResumeVersions versions;
    private static final String HISTORY="/applicant/ai/resumes/{id}/versions";

    @GetMapping(HISTORY)
    public Result<?> history(@PathVariable Long id, @RequestParam(required=false) Long conversationId) {
        return Result.ok(versions.history(id,UserContext.getUserId(),conversationId));
    }

    @GetMapping(HISTORY+"/{version}")
    public Result<?> detail(@PathVariable Long id,@PathVariable Long version,
                            @RequestParam(required=false) Long conversationId) {
        return Result.ok(versions.detail(id,UserContext.getUserId(),version,conversationId));
    }

    public record Apply(String baseHash,Long conversationId) {}

    @PostMapping(HISTORY+"/{version}/apply")
    public Result<?> apply(@PathVariable Long id,@PathVariable Long version,@RequestBody Apply body) {
        service.apply(id,UserContext.getUserId(),version,body.baseHash(),body.conversationId());
        return Result.ok(true);
    }

    public record Submission(ResumeReadService.Query query,ResumePatch patch) {}

    @PostMapping("/internal/ai/tools/submit-resume-patch")
    public Result<?> submit(@RequestBody Submission body) {
        try {
            return Result.ok(service.submit(body.query(),body.patch()));
        } catch (ResumePatch.Correction rejected) {
            // Read-only merge rejected before any version was created.
            return Result.fail(422,rejected.reason);
        }
    }

    @GetMapping("/applicant/ai/resume-lock")
    public Result<Boolean> lock(@RequestParam Long resumeId) {
        return Result.ok(service.busy(resumeId,UserContext.getUserId()));
    }

    @PostMapping("/internal/ai/tools/read-resume")
    public Result<?> read(@RequestBody ResumeReadService.Query query) {
        return Result.ok(service.read(query));
    }

}
