package com.wcc.server.security;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.server.config.properties.AiCryptoProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * 本机 AI API Key 加解密服务（AES-256-GCM，AAD 绑定 userId + providerId）。
 * 未配置主密钥时允许应用正常启动，仅在实际读写数据库密文时报错提示。
 */
@Component
public class AiCryptoService {

    private static final String PREFIX = "v1:";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;

    private final SecretKey secretKey;
    private final SecureRandom random = new SecureRandom();

    public AiCryptoService(AiCryptoProperties properties) {
        String raw = properties.getMasterKey();
        if (raw == null || raw.isBlank()) {
            this.secretKey = null;
        } else {
            byte[] decoded = decodeMasterKey(raw.trim());
            this.secretKey = new SecretKeySpec(decoded, "AES");
        }
    }

    public boolean isConfigured() {
        return secretKey != null;
    }

    public String encrypt(long userId, long providerId, String plaintext) {
        SecretKey key = requireKey();
        if (plaintext == null || plaintext.isEmpty()) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "API Key 不能为空");
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(aad(userId, providerId));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[IV_LENGTH + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, IV_LENGTH);
            System.arraycopy(encrypted, 0, combined, IV_LENGTH, encrypted.length);
            return PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException e) {
            throw new BaseException(ErrorCode.SYSTEM_ERROR, "API Key 加密失败");
        }
    }

    public String decrypt(long userId, long providerId, String ciphertext) {
        if (ciphertext == null || ciphertext.isBlank()) {
            return null;
        }
        SecretKey key = requireKey();
        if (!ciphertext.startsWith(PREFIX)) {
            throw new BaseException(ErrorCode.SYSTEM_ERROR, "API Key 密文格式无效，请重新配置密钥");
        }
        try {
            byte[] combined = Base64.getDecoder().decode(ciphertext.substring(PREFIX.length()));
            if (combined.length <= IV_LENGTH + (TAG_BITS / 8)) {
                throw new BaseException(ErrorCode.SYSTEM_ERROR, "API Key 密文已损坏，请重新配置密钥");
            }
            byte[] iv = Arrays.copyOfRange(combined, 0, IV_LENGTH);
            byte[] body = Arrays.copyOfRange(combined, IV_LENGTH, combined.length);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(aad(userId, providerId));
            return new String(cipher.doFinal(body), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new BaseException(ErrorCode.SYSTEM_ERROR, "API Key 解密失败，请确认 AI_CRYPTO_MASTER_KEY 未变更或重新配置密钥");
        }
    }

    private SecretKey requireKey() {
        if (secretKey == null) {
            throw new BaseException(ErrorCode.SERVICE_UNAVAILABLE,
                    "未配置本机密钥加密主密钥 AI_CRYPTO_MASTER_KEY，请先在本地配置并重启后端服务");
        }
        return secretKey;
    }

    private static byte[] aad(long userId, long providerId) {
        return ("resumeplus:ai-provider:" + userId + ":" + providerId).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] decodeMasterKey(String value) {
        if (value.matches("^[0-9a-fA-F]{64}$")) {
            byte[] bytes = new byte[32];
            for (int i = 0; i < 32; i++) {
                bytes[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
            }
            return bytes;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(value);
            if (decoded.length == 32) {
                return decoded;
            }
        } catch (IllegalArgumentException ignored) {
            // fall through
        }
        throw new IllegalStateException("AI_CRYPTO_MASTER_KEY 必须为 32 字节 Base64 或 64 位十六进制密钥");
    }
}
