package com.wcc.server.aspect;

import com.wcc.server.annotation.RequireAdminType;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wcc.common.context.UserContext;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.SysAdmin;
import com.wcc.server.mapper.SysAdminMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.stereotype.Component;

/**
 * 管理员职能权限校验：方法上标注 {@link RequireAdminType} 时执行。
 * 超级管理员（admin_type=0）恒放行，其余按注解 value 判断。
 */
@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class RequireAdminTypeAspect {

    private final SysAdminMapper sysAdminMapper;

    @Before("@annotation(requireAdminType)")
    public void check(JoinPoint joinPoint, RequireAdminType requireAdminType) {
        Long userId = UserContext.getUserId();
        if (userId == null) {
            throw new BaseException(ErrorCode.UNAUTHENTICATED, "未登录");
        }
        SysAdmin admin = sysAdminMapper.selectOne(
                new LambdaQueryWrapper<SysAdmin>()
                        .eq(SysAdmin::getUserId, userId)
                        .eq(SysAdmin::getIsDeleted, (byte) 0));
        if (admin == null || admin.getAdminType() == null) {
            throw new BaseException(ErrorCode.FORBIDDEN, "无管理员权限");
        }
        int type = admin.getAdminType().getCode();
        // 超级管理员恒放行
        if (type == 0) {
            return;
        }
        for (int allowed : requireAdminType.value()) {
            if (allowed == type) {
                return;
            }
        }
        log.warn("管理员职能越权被拦截: userId={}, adminType={}", userId, type);
        throw new BaseException(ErrorCode.FORBIDDEN, "该账号无此操作权限");
    }
}
