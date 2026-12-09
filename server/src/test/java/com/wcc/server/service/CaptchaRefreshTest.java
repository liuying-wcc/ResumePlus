package com.wcc.server.service;

import com.google.code.kaptcha.Producer;
import com.wcc.common.exception.BaseException;
import com.wcc.server.annotation.RateLimit;
import com.wcc.server.controller.AuthController;
import com.wcc.server.service.impl.SysUserServiceImpl;
import com.wcc.server.utils.RedisKeys;
import com.wcc.server.utils.RedisPolicy;
import com.wcc.server.utils.RedisUtils;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.script.RedisScript;

import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CaptchaRefreshTest {
    private final RecordingRedis redis = new RecordingRedis();
    private boolean imageGenerated;
    private final Producer producer = new Producer() {
        public String createText() { return "aB12"; }
        public BufferedImage createImage(String text) {
            imageGenerated = true;
            return new BufferedImage(100, 40, BufferedImage.TYPE_INT_RGB);
        }
    };

    private SysUserServiceImpl service(Producer source) {
        return new SysUserServiceImpl(source, redis, null, null, null, null, null, null, null, null);
    }

    private class RecordingRedis extends RedisUtils {
        List<String> keys;
        String[] args;
        RecordingRedis() { super(null, null); }
        @Override
        @SuppressWarnings("unchecked")
        public <T> T executeText(RedisScript<T> script, List<String> keys, String... args) {
            assertTrue(imageGenerated, "图片生成失败前不能替换 Redis 记录");
            this.keys = keys;
            this.args = args;
            return (T) Long.valueOf(1);
        }
    }

    @Test
    void firstLoadNeedsNoOldKeyAndReturnsImageWithFiveMinuteTtl() {
        var result = service(producer).generateCaptcha(null);
        assertTrue(result.getCaptchaKey().matches("[0-9a-f]{32}"));
        assertTrue(result.getCaptchaImage().startsWith("data:image/jpeg;base64,"));
        assertEquals(List.of(RedisKeys.captcha(result.getCaptchaKey())), redis.keys);
        assertArrayEquals(new String[]{"aB12", "300000"}, redis.args);
    }

    @Test
    void refreshReplacesOnlyTheSpecifiedCaptcha() {
        String oldKey = "0123456789abcdef0123456789abcdef";
        var result = service(producer).generateCaptcha(oldKey);
        assertNotEquals(oldKey, result.getCaptchaKey());
        assertEquals(List.of(RedisKeys.captcha(result.getCaptchaKey()), RedisKeys.captcha(oldKey)), redis.keys);
    }

    @Test
    void invalidOldKeysCannotReachRedis() {
        for (String key : List.of("", " ", "*", "resumeplus:auth:refresh-token:x", "a".repeat(33))) {
            assertThrows(BaseException.class, () -> service(producer).generateCaptcha(key));
        }
        assertNull(redis.keys);
    }

    @Test
    void imageFailureKeepsOldCaptchaUntouched() {
        Producer broken = new Producer() {
            public String createText() { return "aB12"; }
            public BufferedImage createImage(String text) { throw new IllegalStateException("image failed"); }
        };
        assertThrows(IllegalStateException.class,
                () -> service(broken).generateCaptcha("a".repeat(32)));
        assertNull(redis.keys);
    }

    @Test
    void captchaEndpointHasIndependentRateLimit() throws Exception {
        var limit = AuthController.class.getMethod("captcha", String.class).getAnnotation(RateLimit.class);
        assertNotNull(limit);
        assertEquals(RedisKeys.CAPTCHA_RATE, limit.key());
        assertEquals(20, limit.limit());
        assertEquals(RedisPolicy.RATE_WINDOW_SECONDS, limit.window());
    }
}
