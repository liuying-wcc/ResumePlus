package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.ResumePrivacyDTO;
import com.wcc.pojo.vo.ResumePrivacyVO;
import com.wcc.server.service.ResumePrivacyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/applicant/resumes/{id}/privacy")
@RequiredArgsConstructor
public class ResumePrivacyController {
    private final ResumePrivacyService service;

    @GetMapping
    public Result<ResumePrivacyVO> get(@PathVariable Long id) {
        return Result.ok(service.get(id, UserContext.getUserId()));
    }

    @PutMapping
    public Result<?> update(@PathVariable Long id, @RequestBody ResumePrivacyDTO dto) {
        service.update(id, UserContext.getUserId(), dto);
        return Result.ok(null);
    }
}
