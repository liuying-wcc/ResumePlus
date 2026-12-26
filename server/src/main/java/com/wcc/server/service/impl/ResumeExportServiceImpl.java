package com.wcc.server.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.Margin;
import com.microsoft.playwright.options.Media;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.entity.Template;
import com.wcc.server.config.properties.ResumePlusProperties;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.ResumeExportService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 简历导出服务实现（复用前端 ResumeRender，由 Playwright 打印 A4 PDF）
 * <p>
 * 前置条件：由管理员提前安装 Chromium 无头浏览器，业务请求禁止自动下载。
 */
@Service
@Slf4j
public class ResumeExportServiceImpl implements ResumeExportService {

    private final com.wcc.server.service.ResumeContentService contentService;
    private final ResumeRepository resumeRepository;
    private final ResumeContentRepository resumeContentRepository;
    private final TemplateRepository templateRepository;
    private final ObjectMapper objectMapper;

    private final ResumePlusProperties resumePlusProperties;

    public ResumeExportServiceImpl(com.wcc.server.service.ResumeContentService contentService, ResumeRepository resumeRepository,
                                   ResumeContentRepository resumeContentRepository,
                                   TemplateRepository templateRepository,
                                   ObjectMapper objectMapper,
                                   ResumePlusProperties resumePlusProperties) {
        Assert.notNull(resumePlusProperties.getExport().getPrintPageUrl(),
                "resumeplus.export.print-page-url must be configured");
        this.contentService = contentService;
        this.resumeRepository = resumeRepository;
        this.resumeContentRepository = resumeContentRepository;
        this.templateRepository = templateRepository;
        this.objectMapper = objectMapper;
        this.resumePlusProperties = resumePlusProperties;
    }

    @Override
    public byte[] exportPdf(Long resumeId, Long userId) {
        // 1. 校验简历归属
        Resume resume = resumeRepository.getById(resumeId);
        if (resume == null || !resume.getUserId().equals(userId)) {
            throw new BaseException(ErrorCode.NOT_FOUND, "简历不存在");
        }

        contentService.initialize(resumeId,userId);

        // 2. 查模板
        Template template = resume.getTemplateId() == null
                ? null : templateRepository.getById(resume.getTemplateId());

        // 3. 查内容模块
        List<ResumeContent> contents = resumeContentRepository.lambdaQuery()
                .eq(ResumeContent::getResumeId, resumeId).eq(ResumeContent::getIsDeleted, 0)
                .orderByAsc(ResumeContent::getSortOrder)
                .list();

        // 4. 只组装数据，布局和富文本展示统一复用前端 ResumeRender。
        Map<String, Object> modules = com.wcc.server.utils.ModuleDocuments.pack(contents, resume.getLanguage());
        Map<String, Object> payload = new HashMap<>();
        payload.put("modules", modules);
        payload.put("templateConfig", template == null ? null : template.getConfigJson());

        // 5. 在独立浏览器页面中注入已通过归属校验的数据并打印。
        return renderPdf(payload);
    }

    /** 渲染 PDF：Playwright 无头 Chromium 打印 A4 */
    private byte[] renderPdf(Map<String, Object> payload) {
        // 必须在驱动首次初始化前禁用下载；只设置 launch 选项无法阻止默认浏览器安装。
        Playwright.CreateOptions options = new Playwright.CreateOptions()
                .setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1"));
        try (Playwright playwright = Playwright.create(options)) {
            Browser chromium;
            try {
                chromium = playwright.chromium().launch(
                        new BrowserType.LaunchOptions().setHeadless(true));
            } catch (PlaywrightException e) {
                log.error("PDF 导出服务不可用：Chromium 浏览器未安装或无法启动", e);
                throw new BaseException(ErrorCode.SERVICE_UNAVAILABLE, "PDF 导出服务不可用：Chromium 浏览器未安装或无法启动，请联系管理员");
            }
            try (Browser browser = chromium) {
                Page page = browser.newPage();
                page.setDefaultTimeout(30_000);
                page.setViewportSize(794, 1123);
                page.emulateMedia(new Page.EmulateMediaOptions().setMedia(Media.PRINT));
                var response = page.navigate(resumePlusProperties.getExport().getPrintPageUrl());
                if (response == null || !response.ok()) {
                    throw new BaseException(ErrorCode.SERVICE_UNAVAILABLE, "PDF 打印页面不可用，请联系管理员检查前端部署");
                }
                page.waitForFunction("() => typeof window.__renderResume === 'function'");
                // 先用 Jackson 序列化为 JSON 字符串再由浏览器 JSON.parse：
                // 1) 避免把用户内容拼接为可执行脚本；2) 规避 Playwright Java 序列化器不支持 Long/BigDecimal 等类型的问题。
                page.evaluate("json => window.__renderResume(JSON.parse(json))",
                        objectMapper.writeValueAsString(payload));
                byte[] pdf = page.pdf(new Page.PdfOptions()
                        .setFormat("A4")
                        .setPreferCSSPageSize(true)
                        .setPrintBackground(true)
                        .setMargin(new Margin()
                                .setTop("0").setRight("0").setBottom("0").setLeft("0")));
                log.info("PDF 导出成功，大小 {} 字节", pdf.length);
                return pdf;
            }
        } catch (BaseException e) {
            throw e;
        } catch (Exception e) {
            log.error("PDF 导出失败", e);
            throw new BaseException(ErrorCode.SYSTEM_ERROR, "PDF 导出失败，请联系管理员检查 PDF 渲染服务");
        }
    }

}
