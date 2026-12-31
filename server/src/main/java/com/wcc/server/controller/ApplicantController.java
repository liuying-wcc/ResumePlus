package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.ContentUpdateDTO;
import com.wcc.pojo.dto.ResumeCreateDTO;
import com.wcc.pojo.dto.ResumeTopDTO;
import com.wcc.pojo.dto.ResumeUpdateDTO;
import com.wcc.pojo.vo.ContentVO;
import com.wcc.pojo.vo.PageResult;
import com.wcc.pojo.vo.ResumeDetailVO;
import com.wcc.pojo.vo.ResumeListVO;
import com.wcc.server.service.ResumeContentService;
import com.wcc.server.service.ResumeExportService;
import com.wcc.server.service.ResumeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 本机所有者的正式简历与内容模块接口
 */
@RestController
@RequestMapping("/applicant")
@RequiredArgsConstructor
@Slf4j
public class ApplicantController {

    private final ResumeService resumeService;
    private final ResumeContentService resumeContentService;
    private final ResumeExportService resumeExportService;

    @GetMapping("/resumes")
    public Result<PageResult<ResumeListVO>> listResumes(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long jobId,
            @RequestParam(defaultValue = "false") boolean ignoreTop) {
        Long userId = UserContext.getUserId();
        return Result.ok(resumeService.listResumes(userId, page, size, jobId, ignoreTop));
    }

    @PostMapping("/resumes")
    public Result<Long> createResume(
            @RequestBody ResumeCreateDTO dto,
            @RequestParam(required = false) Long jobId,
            @RequestHeader("Idempotency-Key") String key) {
        Long userId = UserContext.getUserId();
        Long resumeId = resumeService.createResume(userId, dto, jobId, key);
        log.info("新建简历: userId={}, resumeId={}", userId, resumeId);
        return Result.ok(resumeId);
    }

    @GetMapping("/resumes/{id}")
    public Result<ResumeDetailVO> getResumeDetail(@PathVariable Long id) {
        Long userId = UserContext.getUserId();
        return Result.ok(resumeService.getResumeDetail(id, userId));
    }

    @PutMapping("/resumes/{id}")
    public Result<?> updateResume(@PathVariable Long id, @RequestBody ResumeUpdateDTO dto) {
        Long userId = UserContext.getUserId();
        resumeService.updateResume(id, userId, dto);
        return Result.ok(null);
    }

    @DeleteMapping("/resumes/{id}")
    public Result<?> deleteResume(@PathVariable Long id) {
        Long userId = UserContext.getUserId();
        resumeService.deleteResume(id, userId);
        log.info("删除简历: userId={}, resumeId={}", userId, id);
        return Result.ok(null);
    }

    @PostMapping("/resumes/{id}/duplicate")
    public Result<Long> duplicateResume(
            @PathVariable Long id,
            @RequestParam(required = false) Long jobId,
            @RequestHeader("Idempotency-Key") String key) {
        Long userId = UserContext.getUserId();
        Long newResumeId = resumeService.duplicateResume(id, userId, jobId, key);
        log.info("复制简历: userId={}, sourceId={}, newId={}, jobId={}", userId, id, newResumeId, jobId);
        return Result.ok(newResumeId);
    }

    @PutMapping("/resumes/{id}/top")
    public Result<?> setTopResume(@PathVariable Long id, @RequestBody ResumeTopDTO dto) {
        Long userId = UserContext.getUserId();
        resumeService.setTopResume(id, userId, dto.getIsTop());
        return Result.ok(null);
    }

    @PostMapping("/resumes/{id}/content")
    public Result<ContentVO> createContent(@PathVariable Long id, @RequestBody ContentUpdateDTO dto) {
        return Result.ok(resumeContentService.createModule(id, UserContext.getUserId(), dto.getModuleType(), dto.getModuleData()));
    }

    @PutMapping("/resumes/{id}/content/order")
    public Result<?> orderContent(@PathVariable Long id, @RequestBody List<Long> ids) {
        resumeContentService.reorder(id, UserContext.getUserId(), ids);
        return Result.ok(null);
    }

    @PutMapping("/resumes/{id}/content/{contentId}")
    public Result<?> updateContent(@PathVariable Long id, @PathVariable Long contentId, @RequestBody ContentUpdateDTO dto) {
        resumeContentService.updateModule(id, UserContext.getUserId(), contentId, dto.getModuleData());
        return Result.ok(null);
    }

    @DeleteMapping("/resumes/{id}/content/{contentId}")
    public Result<?> deleteContent(@PathVariable Long id, @PathVariable Long contentId) {
        resumeContentService.deleteModule(id, UserContext.getUserId(), contentId);
        return Result.ok(null);
    }

    @PostMapping("/resumes/{id}/export")
    public ResponseEntity<byte[]> exportResume(@PathVariable Long id) {
        Long userId = UserContext.getUserId();
        byte[] pdf = resumeExportService.exportPdf(id, userId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PDF_VALUE)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"resume.pdf\"")
                .body(pdf);
    }
}
