package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.AiReference;
import com.wcc.pojo.vo.SuggestionApplyVO;
import com.wcc.server.service.AiContextReadService;
import com.wcc.server.service.ResumePatch;
import com.wcc.server.service.ResumeReadService;
import com.wcc.server.service.ResumeSuggestions;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AiResumeToolController {

    private static final String PATH = "/applicant/ai/resumes/{id}/suggestions";

    private final ResumeReadService service;
    private final ResumeSuggestions suggestions;
    private final AiContextReadService aiContext;

    @GetMapping(PATH)
    public Result<?> list(@PathVariable Long id, @RequestParam Long conversationId) {
        return Result.ok(suggestions.list(UserContext.getUserId(), id, conversationId));
    }

    public record Apply(Long conversationId) {}

    @PostMapping(PATH + "/{suggestion}/apply")
    public Result<SuggestionApplyVO> apply(
            @PathVariable Long id,
            @PathVariable Long suggestion,
            @RequestBody Apply body) {
        return Result.ok(suggestions.resolve(UserContext.getUserId(), id, body.conversationId(), suggestion, true));
    }

    @DeleteMapping(PATH + "/{suggestion}")
    public Result<Boolean> ignore(
            @PathVariable Long id,
            @PathVariable Long suggestion,
            @RequestParam Long conversationId) {
        suggestions.resolve(UserContext.getUserId(), id, conversationId, suggestion, false);
        return Result.ok(true);
    }

    public record Binding(
            Long userId, Long resumeId, String requestId, Long conversationId, List<AiReference> references) {}

    @PostMapping("/internal/ai/tools/bind-conversation")
    public Result<?> bind(@RequestBody Binding body) {
        var q = new ResumeReadService.Query(body.userId(), body.resumeId(), body.requestId());
        return Result.ok(suggestions.bind(q, body.conversationId(), body.references()));
    }

    public record Submission(ResumeReadService.Query query, ResumePatch patch) {}

    @PostMapping("/internal/ai/tools/submit-resume-patch")
    public Result<?> submit(@RequestBody Submission body) {
        try {
            return Result.ok(suggestions.submit(body.query(), body.patch()));
        } catch (ResumePatch.Correction rejected) {
            // 本次修改被拒绝，保留上一份有效暂存。
            return Result.fail(422, rejected.reason);
        }
    }

    @GetMapping("/applicant/ai/resume-lock")
    public Result<Boolean> lock(@RequestParam Long resumeId) {
        return Result.ok(service.busy(resumeId, UserContext.getUserId()));
    }

    @PostMapping("/internal/ai/tools/read-resume")
    public Result<?> read(
            @RequestBody ResumeReadService.Query query,
            @RequestParam(required = false) String suggestionId) {
        return Result.ok(suggestions.read(query, suggestionId));
    }

    public record ProfileReadRequest(ResumeReadService.Query query, List<String> categories) {}

    /** AI 对话按需只读基础简历素材库（需 AI_INTERNAL + run_config.allowReadProfile == true，严禁 info / source_detail）。 */
    @PostMapping("/internal/ai/tools/read-profile-items")
    public Result<?> readProfileItems(@RequestBody ProfileReadRequest body) {
        if (body == null) {
            return Result.fail(4001, "请求参数不正确");
        }
        return Result.ok(aiContext.readProfileItemsForRun(body.query(), body.categories()));
    }
}
