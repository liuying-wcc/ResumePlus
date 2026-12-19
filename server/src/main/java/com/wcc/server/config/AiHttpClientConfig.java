package com.wcc.server.config;

import java.net.http.HttpClient;
import com.wcc.server.config.properties.AiServiceProperties;
import org.springframework.context.annotation.*;

@Configuration
public class AiHttpClientConfig {
    @Bean
    public HttpClient aiHttpClient(AiServiceProperties properties) {
        // Uvicorn 使用 HTTP/1.1。禁用明文 HTTP/2 升级，避免 POST 请求体在协商时丢失。
        return HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.getConnectTimeout())
                .build();
    }
}
