package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.MsgInbox;
import com.wcc.server.mapper.MsgInboxMapper;
import com.wcc.server.repository.MsgInboxRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MsgInboxRepositoryImpl extends ServiceImpl<MsgInboxMapper,MsgInbox> implements MsgInboxRepository {
}
