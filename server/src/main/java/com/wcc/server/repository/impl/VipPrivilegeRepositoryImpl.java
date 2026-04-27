package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.VipPrivilege;
import com.wcc.server.mapper.VipPrivilegeMapper;
import com.wcc.server.repository.VipPrivilegeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class VipPrivilegeRepositoryImpl extends ServiceImpl<VipPrivilegeMapper, VipPrivilege> implements VipPrivilegeRepository {
}
