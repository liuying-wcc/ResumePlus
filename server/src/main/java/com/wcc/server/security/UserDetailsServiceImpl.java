package com.wcc.server.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wcc.pojo.entity.SysUser;
import com.wcc.server.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 从数据库加载用户信息，用于登录认证。
 * Spring Security 的 DaoAuthenticationProvider 会调用此服务。
 */
@Service
@RequiredArgsConstructor
public class UserDetailsServiceImpl implements UserDetailsService {

    private final SysUserMapper sysUserMapper;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // 1. 从数据库按用户名查询用户
        SysUser sysUser = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUserName, username)
                        .eq(SysUser::getIsDeleted, (byte) 0)
        );
        if (sysUser == null || !sysUser.isLocalOwner()) {
            throw new UsernameNotFoundException("本机账号不可用");
        }

        return new LoginUser(
                sysUser.getId(),
                sysUser.getUserName(),
                sysUser.getPassWord(),
                sysUser.getAvatar(),
                sysUser.getUserType(),
                List.of(new SimpleGrantedAuthority("ROLE_OWNER"))
        );
    }
}
