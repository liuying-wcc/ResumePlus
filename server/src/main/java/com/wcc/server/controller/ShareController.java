package com.wcc.server.controller;

import com.wcc.common.result.Result;
import com.wcc.pojo.dto.ShareQueryDTO;
import com.wcc.pojo.vo.ShareDataVO;
import com.wcc.server.service.ResumeShareService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公开分享接口（无需登录，SecurityConfig 已放行 /share/**）
 */
@RestController
@RequestMapping("/share")
@RequiredArgsConstructor
@Slf4j
public class ShareController {

    private final ResumeShareService resumeShareService;

    /**
     * 公开查询分享数据（校验密码 + 过期）
     * <p>
     * 返回简历渲染所需数据，不泄露 userId 等敏感字段。
     */
    @PostMapping("/query")
    public Result<ShareDataVO> queryShare(@RequestBody ShareQueryDTO dto) {
        return Result.ok(resumeShareService.queryShare(dto));
    }
}
