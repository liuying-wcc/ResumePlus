package com.wcc.server.service;

import com.wcc.pojo.dto.ShareDTO;
import com.wcc.pojo.dto.ShareQueryDTO;
import com.wcc.pojo.vo.ShareDataVO;
import com.wcc.pojo.vo.ShareVO;

public interface ResumeShareService {

    /**
     * 生成分享链接（一个简历保留一条有效分享，重复生成则更新密码/有效期）
     */
    ShareVO createShare(Long userId, Long resumeId, ShareDTO dto);

    /**
     * 公开查询分享数据（校验密码 + 过期时间，view_count + 1）
     */
    ShareDataVO queryShare(ShareQueryDTO dto);
}
