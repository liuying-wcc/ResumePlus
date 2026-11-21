package com.wcc.server.config.properties;

import com.wcc.server.security.JwtUtils;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ConfigurationPropertiesTest {

    private static final String TEST_SECRET = "test-only-secret-with-at-least-32-bytes-for-hmac";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfiguration.class);

    @Test
    void defaultsAreUsedWhenOptionalPropertiesAreAbsent() {
        runner.withPropertyValues("jwt.secret=" + TEST_SECRET).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ResumePlusProperties.class).getUploadDir()).isEqualTo("./uploads");
            JwtUtils jwt = context.getBean(JwtUtils.class);
            assertTokenLifetime(jwt, jwt.generateAccessToken(1L, "APPLICANT"), 7_200_000);
            assertTokenLifetime(jwt, jwt.generateRefreshToken(1L, "APPLICANT"), 604_800_000);
        });
    }

    @Test
    void hyphenatedAndNestedPropertiesAreBoundAndUsedByJwt() {
        runner.withPropertyValues(
                "jwt.secret=" + TEST_SECRET,
                "jwt.expiration=120000",
                "jwt.refresh-expiration=600000",
                "resumeplus.upload-dir=./custom-uploads",
                "resumeplus.export.print-page-url=http://frontend:5173/print/resume"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            ResumePlusProperties properties = context.getBean(ResumePlusProperties.class);
            assertThat(properties.getUploadDir()).isEqualTo("./custom-uploads");
            assertThat(properties.getExport().getPrintPageUrl())
                    .isEqualTo("http://frontend:5173/print/resume");
            JwtUtils jwt = context.getBean(JwtUtils.class);
            assertTokenLifetime(jwt, jwt.generateAccessToken(1L, "APPLICANT"), 120_000);
            assertTokenLifetime(jwt, jwt.generateRefreshToken(1L, "APPLICANT"), 600_000);
        });
    }

    @Test
    void productionYamlResolvesDeploymentEnvironmentVariables() {
        runner.withPropertyValues(
                "spring.config.location=classpath:/application.yml",
                "spring.profiles.active=prod"
        ).withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                new SystemEnvironmentPropertySource("deployment-environment", Map.<String, Object>of(
                        "JWT_SECRET", TEST_SECRET,
                        "JWT_EXPIRATION", "180000",
                        "JWT_REFRESH_EXPIRATION", "900000",
                        "UPLOAD_DIR", "/srv/resumeplus/uploads",
                        "RESUME_PRINT_PAGE_URL", "http://frontend/print/resume"
                ))
        )).withInitializer(new ConfigDataApplicationContextInitializer()).run(context -> {
            assertThat(context).hasNotFailed();
            JwtProperties jwtProperties = context.getBean(JwtProperties.class);
            assertThat(jwtProperties.getSecret()).isEqualTo(TEST_SECRET);
            assertThat(jwtProperties.getExpiration()).isEqualTo(180_000);
            assertThat(jwtProperties.getRefreshExpiration()).isEqualTo(900_000);
            ResumePlusProperties properties = context.getBean(ResumePlusProperties.class);
            assertThat(properties.getUploadDir()).isEqualTo("/srv/resumeplus/uploads");
            assertThat(properties.getExport().getPrintPageUrl()).isEqualTo("http://frontend/print/resume");
            JwtUtils jwt = context.getBean(JwtUtils.class);
            assertTokenLifetime(jwt, jwt.generateAccessToken(1L, "APPLICANT"), 180_000);
            assertTokenLifetime(jwt, jwt.generateRefreshToken(1L, "APPLICANT"), 900_000);
        });
    }

    @Test
    void invalidExpirationPreventsStartup() {
        runner.withPropertyValues("jwt.secret=" + TEST_SECRET, "jwt.expiration=invalid")
                .run(context -> assertThat(context).hasFailed());
    }

    private static void assertTokenLifetime(JwtUtils jwt, String token, long expectedMillis) {
        Claims claims = jwt.parseToken(token);
        assertThat(claims.getExpiration().getTime() - claims.getIssuedAt().getTime())
                .isEqualTo(expectedMillis);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties({JwtProperties.class, ResumePlusProperties.class})
    @Import(JwtUtils.class)
    static class PropertiesConfiguration {
    }
}
