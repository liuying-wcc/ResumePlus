package com.wcc.server.service;

import com.wcc.pojo.vo.PolishVO;

/**
 * AI 润色服务（离线规则模板）
 */
public interface AiPolishService {

    /**
     * 润色一段文本：缺失强动词则补强动词开头，附改进建议
     */
    PolishVO polish(String text);
}
