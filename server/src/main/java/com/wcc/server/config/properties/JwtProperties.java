package com.wcc.server.config.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** JWT 签名和有效期配置，有效期单位为毫秒。 */
@Getter
@Setter
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /** 签名密钥，由各环境配置提供，不设置默认值。 */
    private String secret;

    /** Access Token 默认有效期：2 小时。 */
    private long expiration = 7_200_000;

    /** Refresh Token 默认有效期：7 天。 */
    private long refreshExpiration = 604_800_000;
}
