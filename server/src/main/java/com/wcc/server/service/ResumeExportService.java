package com.wcc.server.service;

/**
 * 简历导出服务
 */
public interface ResumeExportService {

    /**
     * 导出简历为 A4 PDF
     * <p>
     * 流程：查询 resume + content + template → 构建内联 HTML → Playwright 无头浏览器打印 A4 PDF。
     *
     * @return PDF 字节流
     */
    byte[] exportPdf(Long resumeId, Long userId);
}
