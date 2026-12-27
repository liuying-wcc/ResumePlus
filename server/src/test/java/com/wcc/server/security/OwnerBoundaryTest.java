package com.wcc.server.security;

import com.wcc.pojo.entity.SysUser;
import com.wcc.pojo.enums.UserTypeEnum;
import com.wcc.server.utils.RedisKeys;
import com.wcc.server.utils.RedisUtils;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OwnerBoundaryTest {
    @Test void oneActiveOwnerOnly() {
        var account = SysUser.builder().userType(UserTypeEnum.JOB_SEEKER).status((byte)1).build();
        assertFalse(account.isLocalOwner());
        account.setOwnerSlot(1);
        assertTrue(account.isLocalOwner());
        account.setStatus((byte)0);
        assertFalse(account.isLocalOwner());
        account.setStatus((byte)1);
        account.setIsDeleted((byte)1);
        assertFalse(account.isLocalOwner());
        account.setIsDeleted((byte)0);
        account.setUserType(UserTypeEnum.ADMIN);
        assertFalse(account.isLocalOwner());
    }

    @Test void prefixIsMandatoryEvenForMultiKeyScripts() {
        var keys = List.of(RedisKeys.captcha("sample"), RedisKeys.revokedToken("id"), RedisKeys.refreshToken("id"),
                RedisKeys.userSessions(9L), RedisKeys.refreshGrace("id"), RedisKeys.LOGIN_RATE.replace("{ip}","::1"),
                RedisKeys.REFRESH_RATE.replace("{ip}","127.0.0.1"),RedisKeys.CAPTCHA_RATE.replace("{ip}","127.0.0.1"));
        for (var key: keys) assertEquals(key, RedisKeys.requireValid(key));
        for (var invalid: List.of("auth:captcha:a","resumeplus:resumeplus:auth:q","resumeplus:auth::","resumeplus:auth:x:*",
                "resumeplus:msg:unread:1","resumeplus:auth:captcha:a:b","resumeplus:rate:register:127.0.0.1", RedisKeys.LOGIN_RATE)) {
            assertThrows(IllegalArgumentException.class, () -> RedisKeys.requireValid(invalid));
            assertThrows(IllegalArgumentException.class, () -> new RedisUtils(null).exists(invalid));
            assertThrows(IllegalArgumentException.class, () -> new RedisUtils(null)
                    .executeText(null,List.of(keys.get(0),invalid)));
        }
    }
}
