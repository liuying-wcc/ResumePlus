package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.SysUser;
import com.wcc.server.mapper.SysUserMapper;
import com.wcc.server.repository.SysUserRepository;
import org.springframework.stereotype.Service;

@Service
public class SysUserRepositoryImpl extends ServiceImpl<SysUserMapper, SysUser> implements SysUserRepository {
}
