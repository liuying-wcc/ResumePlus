package com.wcc.server.service;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CliCredentials {
    private final JdbcTemplate db;
    private static final SecureRandom RANDOM = new SecureRandom();

    private static String digest(String key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public String issue(long owner) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = "rp_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("""
            INSERT INTO cli_credential(user_id,token_digest,scopes,expires_at)
            VALUES (?,?,'read',DATE_ADD(UTC_TIMESTAMP(),INTERVAL 30 DAY))
            """, owner, digest(token));
        return token;
    }

    public List<Map<String,Object>> list(long owner) {
        return db.queryForList("""
            SELECT id,scopes,created_at,expires_at FROM cli_credential
            WHERE user_id=? AND revoked_at IS NULL AND expires_at>UTC_TIMESTAMP() ORDER BY id DESC
            """, owner);
    }

    public void revoke(long owner,long id) {
        if (db.update("UPDATE cli_credential SET revoked_at=UTC_TIMESTAMP() WHERE id=? AND user_id=? AND revoked_at IS NULL",id,owner)!=1)
            throw new BaseException(ErrorCode.NOT_FOUND);
    }

    public Long owner(String token) {
        if (token == null || !token.matches("rp_[a-zA-Z0-9_-]{43}")) return null;
        return db.query("""
            SELECT u.id FROM cli_credential k JOIN sys_user u ON k.user_id=u.id
            WHERE k.token_digest=? AND k.scopes='read' AND k.revoked_at IS NULL AND k.expires_at>UTC_TIMESTAMP()
              AND u.owner_slot=1 AND u.status=1 AND u.is_deleted=0 AND u.user_type=1
            """, (rs,i)->rs.getLong(1), digest(token)).stream().findFirst().orElse(null);
    }
}
