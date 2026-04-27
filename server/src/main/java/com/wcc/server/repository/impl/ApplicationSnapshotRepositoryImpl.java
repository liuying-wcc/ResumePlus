package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.ApplicationSnapshot;
import com.wcc.server.mapper.ApplicationSnapshotMapper;
import com.wcc.server.repository.ApplicationSnapshotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ApplicationSnapshotRepositoryImpl extends ServiceImpl<ApplicationSnapshotMapper, ApplicationSnapshot> implements ApplicationSnapshotRepository {
}
