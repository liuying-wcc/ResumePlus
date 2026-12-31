package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.JobStatusDTO;
import com.wcc.server.service.JobService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 私人岗位库与岗位-简历关联接口。
 */
@RestController
@RequiredArgsConstructor
public class JobController {

    private final JobService jobs;

    @GetMapping("/applicant/jobs")
    public Result<?> list(@RequestParam(defaultValue = "") String q,
                          @RequestParam(required = false) String status,
                          @RequestParam(defaultValue = "false") boolean archived,
                          @RequestParam(defaultValue = "1") int page,
                          @RequestParam(defaultValue = "20") int size) {
        return Result.ok(jobs.list(UserContext.getUserId(), q, status, archived, page, size));
    }

    @GetMapping("/applicant/jobs/choices")
    public Result<?> choices() {
        return Result.ok(jobs.choices(UserContext.getUserId()));
    }

    @GetMapping("/applicant/jobs/{id}")
    public Result<?> detail(@PathVariable long id) {
        return Result.ok(jobs.detail(UserContext.getUserId(), id));
    }

    @PostMapping("/applicant/jobs/import-preview")
    public Result<?> preview(@RequestBody JobService.Draft body) {
        return Result.ok(jobs.preview(UserContext.getUserId(), body));
    }

    @PostMapping("/applicant/jobs")
    public Result<?> create(@RequestHeader("Idempotency-Key") String key,
                            @RequestBody JobService.Draft body) {
        return Result.ok(jobs.save(UserContext.getUserId(), null, key, body));
    }

    @PutMapping("/applicant/jobs/{id}")
    public Result<?> update(@PathVariable long id,
                            @RequestBody JobService.Draft body) {
        return Result.ok(jobs.save(UserContext.getUserId(), id, null, body));
    }

    @PutMapping("/applicant/jobs/{id}/status")
    public Result<?> updateStatus(@PathVariable long id,
                                  @RequestBody JobStatusDTO body) {
        jobs.updateStatus(UserContext.getUserId(), id, body == null ? null : body.getStatus());
        return Result.ok(true);
    }

    @PutMapping("/applicant/jobs/{id}/archive")
    public Result<?> archive(@PathVariable long id,
                             @RequestParam boolean archived) {
        jobs.archive(UserContext.getUserId(), id, archived);
        return Result.ok(true);
    }

    @PutMapping("/applicant/resumes/{id}/job")
    public Result<?> bind(@PathVariable long id,
                          @RequestBody JobService.Binding body) {
        jobs.bind(UserContext.getUserId(), id, body);
        return Result.ok(true);
    }
}
