package com.wcc.server.config.properties;

import lombok.Data;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 本机 AI API Key 加密主密钥配置（独立于 JWT_SECRET，缺省时不阻断非 AI 启动）。 */
@Data
@ConfigurationProperties("ai.crypto")
public class AiCryptoProperties {
    @ToString.Exclude
    private String masterKey;
}
