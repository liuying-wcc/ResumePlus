package com.wcc.server.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * 通用幂等写入协调服务（基于 write_request 主键行锁与请求体 SHA-256 指纹）。
 * 供新建岗位、新建简历与复制简历复用，确保并发重放只执行一次写入。
 */
@Service
@RequiredArgsConstructor
public class WriteIdempotencyService {

    private final JdbcTemplate db;
    private final ObjectMapper json;

    @Transactional
    public long execute(long userId, String key, Object payload, LongSupplier operation) {
        if (key == null || !key.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new BaseException(ErrorCode.INVALID_ARGUMENT, "缺少有效的请求标识");
        }
        String hash;
        try {
            hash = HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(payload)));
        } catch (Exception e) {
            throw new IllegalStateException("计算幂等指纹失败", e);
        }
        db.update("""
                INSERT INTO write_request(user_id, request_id, fingerprint, result_id) VALUES(?, ?, ?, 0)
                ON DUPLICATE KEY UPDATE result_id = result_id
                """, userId, key, hash);
        Map<String, Object> row = db.queryForMap(
                "SELECT fingerprint, result_id FROM write_request WHERE user_id = ? AND request_id = ? FOR UPDATE",
                userId, key);
        if (!hash.equals(row.get("fingerprint"))) {
            throw new BaseException(ErrorCode.CONFLICT, "请求标识已被用于其他内容，请刷新后重试");
        }
        long existing = ((Number) row.get("result_id")).longValue();
        if (existing != 0) {
            return existing;
        }
        long resultId = operation.getAsLong();
        db.update("UPDATE write_request SET result_id = ? WHERE user_id = ? AND request_id = ?",
                resultId, userId, key);
        return resultId;
    }
}
