package com.wcc.server.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 管理后台接口职能权限注解。
 * <p>
 * value 指定允许访问的 {@link com.wcc.pojo.enums.AdminTypeEnum} code 列表；
 * 超级管理员（code=0）恒放行。
 * 例：@RequireAdminType({1,2}) 表示内容运营 / 审核专员可访问。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireAdminType {
    int[] value() default {};
}
