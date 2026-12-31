package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.ProfileItemReorderDTO;
import com.wcc.pojo.dto.ProfileItemSaveDTO;
import com.wcc.pojo.vo.ProfileItemListVO;
import com.wcc.pojo.vo.ProfileItemSummaryVO;
import com.wcc.pojo.vo.ProfileItemVO;
import com.wcc.server.service.ProfileItemService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 基础简历（九大分类个人素材）维护接口
 */
@RestController
@RequestMapping("/applicant/profile-items")
@RequiredArgsConstructor
public class ProfileItemController {

    private final ProfileItemService profileItemService;

    @GetMapping("/summary")
    public Result<ProfileItemSummaryVO> summary() {
        return Result.ok(profileItemService.summary(UserContext.getUserId()));
    }

    @GetMapping
    public Result<ProfileItemListVO> list(@RequestParam(required = false) String category) {
        return Result.ok(profileItemService.list(UserContext.getUserId(), category));
    }

    @PostMapping
    public Result<ProfileItemVO> create(@RequestBody ProfileItemSaveDTO dto) {
        return Result.ok(profileItemService.create(UserContext.getUserId(), dto));
    }

    @PutMapping("/{id}")
    public Result<ProfileItemVO> update(@PathVariable Long id, @RequestBody ProfileItemSaveDTO dto) {
        return Result.ok(profileItemService.update(UserContext.getUserId(), id, dto));
    }

    @PutMapping("/reorder")
    public Result<?> reorder(@RequestBody ProfileItemReorderDTO dto) {
        profileItemService.reorder(UserContext.getUserId(), dto);
        return Result.ok(null);
    }

    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id) {
        profileItemService.delete(UserContext.getUserId(), id);
        return Result.ok(null);
    }
}
