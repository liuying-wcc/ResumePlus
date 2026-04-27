package com.wcc.server.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class SaTokenConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {

        registry.addInterceptor(new SaInterceptor(handler -> {
                    SaRouter.match("/**")
                            .notMatch("/auth/**")
                            .check(r -> StpUtil.checkLogin());
                    SaRouter.match("/admin/**").check(r -> StpUtil.checkRole("admin"));
                    SaRouter.match("/applicant/**").check(r -> StpUtil.checkRole("applicant"));
                    SaRouter.match("/recruiter/**").check(r -> StpUtil.checkRole("recruiter"));

                }))
                .addPathPatterns("/**");
    }

}
