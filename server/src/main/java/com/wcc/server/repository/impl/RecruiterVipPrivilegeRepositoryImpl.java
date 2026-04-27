package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.RecruiterVipPrivilege;
import com.wcc.server.mapper.RecruiterVipPrivilegeMapper;
import com.wcc.server.repository.RecruiterVipPrivilegeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RecruiterVipPrivilegeRepositoryImpl extends ServiceImpl<RecruiterVipPrivilegeMapper, RecruiterVipPrivilege> implements RecruiterVipPrivilegeRepository {
}
