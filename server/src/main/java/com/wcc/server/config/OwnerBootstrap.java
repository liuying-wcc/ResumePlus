package com.wcc.server.config;

import com.wcc.pojo.entity.SysUser;
import com.wcc.pojo.enums.UserTypeEnum;
import com.wcc.server.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

/** 新库只从进程环境初始化一次。已有账户必须显式迁移，禁止自动认领。 */
@Component
@RequiredArgsConstructor
public class OwnerBootstrap implements ApplicationRunner {
    private final JdbcTemplate db;
    private final SysUserMapper users;
    private final PasswordEncoder encoder;

    @Override
    public void run(ApplicationArguments args) {
        if (db.queryForObject("SELECT COUNT(*) FROM sys_user WHERE owner_slot=1 AND status=1 AND is_deleted=0 AND user_type=1", Integer.class) == 1)
            return;
        if (db.queryForObject("SELECT COUNT(*) FROM sys_user", Integer.class) != 0)
            throw new IllegalStateException("Existing installation: set sys_user.owner_slot=1 for one active, non-deleted account with user_type=1");
        String name = System.getenv("RESUMEPLUS_OWNER_NAME");
        String password = System.getenv("RESUMEPLUS_OWNER_PASSWORD");
        if (name == null || name.isBlank() || name.length()>50 || password == null || password.isBlank()
                || password.length()<8 || password.getBytes(StandardCharsets.UTF_8).length>72)
            throw new IllegalStateException("Set RESUMEPLUS_OWNER_NAME and RESUMEPLUS_OWNER_PASSWORD for first start");
        users.insert(SysUser.builder().userName(name.trim()).passWord(encoder.encode(password))
                .userType(UserTypeEnum.JOB_SEEKER).ownerSlot(1).status((byte)1)
                .createTime(LocalDateTime.now()).updateTime(LocalDateTime.now()).build());
    }
}
