package com.wcc.server.config.properties;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import lombok.Data;
import lombok.ToString;

@Data
@ConfigurationProperties("ai.service")
public class AiServiceProperties {
    private String baseUrl;
    @ToString.Exclude
    private String internalToken;
    private Duration connectTimeout;
    private Duration readTimeout;
    private Duration streamTimeout;
    private Duration sseTimeout;
}
