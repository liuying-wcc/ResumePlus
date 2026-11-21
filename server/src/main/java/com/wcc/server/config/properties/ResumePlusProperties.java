package com.wcc.server.config.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 应用配置：文件上传目录及简历导出页面。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "resumeplus")
public class ResumePlusProperties {

    /** 文件上传根目录，上传服务与静态资源映射共用。 */
    private String uploadDir = "./uploads";

    private final Export export = new Export();

    @Getter
    @Setter
    public static class Export {

        /** 后端可访问的前端打印页面地址，默认值由 application.yml 提供。 */
        private String printPageUrl;
    }
}
