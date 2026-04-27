package com.wcc.server.repository.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wcc.pojo.entity.MsgNotice;
import com.wcc.server.mapper.MsgNoticeMapper;
import com.wcc.server.repository.MsgNoticeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MsgNoticeRepositoryImpl extends ServiceImpl<MsgNoticeMapper, MsgNotice> implements MsgNoticeRepository {
}
