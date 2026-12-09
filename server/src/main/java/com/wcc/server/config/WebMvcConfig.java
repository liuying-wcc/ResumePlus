package com.wcc.server.config;

import com.wcc.server.interceptor.LogInterceptor;
import com.wcc.server.config.properties.ResumePlusProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

/**
 * Web MVC 配置：注册拦截器、静态资源映射等。
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final LogInterceptor logInterceptor;

    private final ResumePlusProperties resumePlusProperties;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(logInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/auth/captcha",   // 验证码图片没必要记录
                        "/error"           // Spring Boot 默认错误路径
                );
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 头像等上传文件访问：/uploads/** → 磁盘 uploads 目录
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(uploadResourceLocation(resumePlusProperties.getUploadDir()));
    }

    static String uploadResourceLocation(String uploadDir) {
        String location = Paths.get(uploadDir).toAbsolutePath().normalize().toUri().toString();
        // 目录尚未创建时 Path.toUri() 不补斜杠；Spring 会将最后一段当作文件名替换。
        return location.endsWith("/") ? location : location + "/";
    }
}
