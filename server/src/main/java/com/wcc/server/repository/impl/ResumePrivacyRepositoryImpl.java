package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.ResumePrivacy;
import com.wcc.server.mapper.ResumePrivacyMapper;
import com.wcc.server.repository.ResumePrivacyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ResumePrivacyRepositoryImpl extends ServiceImpl<ResumePrivacyMapper, ResumePrivacy> implements ResumePrivacyRepository {
}
