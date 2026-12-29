package com.wcc.server.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;

/**
 * 登录认证使用的用户信息，复用框架的密码校验和凭证清理能力。
 */
@Getter
public class LoginUser extends User {

    private static final long serialVersionUID = 1L;

    private final Long userId;
    private final String avatar;

    public LoginUser(Long userId, String username, String password, String avatar,
                     Collection<? extends GrantedAuthority> authorities) {
        super(username, password, authorities);
        this.userId = userId;
        this.avatar = avatar;
    }
}
