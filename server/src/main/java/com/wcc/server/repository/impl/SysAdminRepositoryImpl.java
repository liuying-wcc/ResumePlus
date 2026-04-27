package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.SysAdmin;
import com.wcc.server.mapper.SysAdminMapper;
import com.wcc.server.repository.SysAdminRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SysAdminRepositoryImpl extends ServiceImpl<SysAdminMapper, SysAdmin> implements SysAdminRepository {
}
