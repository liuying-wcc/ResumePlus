package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.*;
import com.wcc.pojo.vo.*;
import com.wcc.server.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class AiModelController {
    private final AiModelService service;

    @GetMapping("/applicant/ai/models")
    public Result<java.util.List<AiModelVO>> models() {
        return Result.ok(service.models(UserContext.getUserId()));
    }
}
