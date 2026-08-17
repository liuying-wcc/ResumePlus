package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.SysOperLog;
import com.wcc.server.mapper.SysOperLogMapper;
import com.wcc.server.repository.SysOperLogRepository;
import org.springframework.stereotype.Service;

@Service
public class SysOperLogRepositoryImpl extends ServiceImpl<SysOperLogMapper, SysOperLog> implements SysOperLogRepository {
}
