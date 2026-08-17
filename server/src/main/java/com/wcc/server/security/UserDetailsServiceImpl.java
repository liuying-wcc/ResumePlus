package com.wcc.server.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wcc.pojo.entity.SysUser;
import com.wcc.server.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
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
        // 1. 从数据库查询用户（支持用户名或手机号登录）
        SysUser sysUser = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUserName, username)
                        .eq(SysUser::getIsDeleted, (byte) 0));
        if (sysUser == null) {
            throw new UsernameNotFoundException("用户不存在: " + username);
        }

        // 2. 检查账号状态
        if (sysUser.getStatus() == 0) {
            throw new UsernameNotFoundException("账号已被禁用");
        }

        // 3. 用户类型 → Spring Security 角色标识
        Integer typeCode = sysUser.getUserType().getCode();
        String roleName;
        if (typeCode == 1) roleName = "APPLICANT";
        else if (typeCode == 2) roleName = "RECRUITER";
        else if (typeCode == 3) roleName = "ADMIN";
        else throw new UsernameNotFoundException("未知用户类型");

        // 4. 构建 UserDetails（使用 username 字段存储 userId）
        return User.withUsername(String.valueOf(sysUser.getId()))
                .password(sysUser.getPassWord())
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_" + roleName)))
                .build();
    }
}
