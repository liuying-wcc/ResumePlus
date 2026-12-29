package com.wcc.server.controller;

import com.wcc.common.context.UserContext;
import com.wcc.common.result.Result;
import com.wcc.pojo.vo.UserProfileVO;
import com.wcc.server.service.SysUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * 个人账号资料接口（需本机所有者登录）
 */
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
@Slf4j
public class UserProfileController {

    private final SysUserService sysUserService;

    /**
     * 获取当前用户账号资料（仅 userId、userName、avatar）
     */
    @GetMapping("/profile")
    public Result<UserProfileVO> profile() {
        return Result.ok(sysUserService.getProfile(UserContext.getUserId()));
    }

    /**
     * 上传头像（multipart/form-data，字段名 file）
     */
    @PostMapping("/avatar")
    public Result<Map<String, String>> uploadAvatar(@RequestParam("file") MultipartFile file) {
        String url = sysUserService.uploadAvatar(UserContext.getUserId(), file);
        return Result.ok(Map.of("url", url));
    }
}
