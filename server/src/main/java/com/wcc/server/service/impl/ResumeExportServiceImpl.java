package com.wcc.server.service.impl;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.Margin;
import com.wcc.common.exception.BaseException;
import com.wcc.pojo.config.ResumeStyleConfig;
import com.wcc.pojo.entity.Resume;
import com.wcc.pojo.entity.ResumeContent;
import com.wcc.pojo.entity.Template;
import com.wcc.server.repository.ResumeContentRepository;
import com.wcc.server.repository.ResumeRepository;
import com.wcc.server.repository.TemplateRepository;
import com.wcc.server.service.ResumeExportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 简历导出服务实现（Playwright 无头浏览器渲染 HTML → A4 PDF）
 * <p>
 * 前置条件：需先执行 <code>playwright install chromium</code> 安装浏览器。
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ResumeExportServiceImpl implements ResumeExportService {

    private final ResumeRepository resumeRepository;
    private final ResumeContentRepository resumeContentRepository;
    private final TemplateRepository templateRepository;

    @Override
    public byte[] exportPdf(Long resumeId, Long userId) {
        // 1. 校验简历归属
        Resume resume = resumeRepository.getById(resumeId);
        if (resume == null || !resume.getUserId().equals(userId)) {
            throw new BaseException("简历不存在", 404);
        }

        // 2. 查模板
        Template template = resume.getTemplateId() == null
                ? null : templateRepository.getById(resume.getTemplateId());

        // 3. 查内容模块
        List<ResumeContent> contents = resumeContentRepository.lambdaQuery()
                .eq(ResumeContent::getResumeId, resumeId)
                .orderByAsc(ResumeContent::getSortOrder)
                .list();

        // 4. 构建 HTML
        String html = buildHtml(resume, template, contents);

        // 5. Playwright 渲染 PDF
        return renderPdf(html);
    }

    // ==================== HTML 构建 ====================

    private String buildHtml(Resume resume, Template template, List<ResumeContent> contents) {
        Map<String, Map<String, Object>> modules = new HashMap<>();
        for (ResumeContent c : contents) {
            if (c.getModuleData() != null) {
                modules.put(String.valueOf(c.getModuleType().getCode()), c.getModuleData());
            }
        }
        Map<String, Object> basic = modules.getOrDefault("1", Map.of());
        List<?> work = listOf(modules.get("2"), "items");
        List<?> edu = listOf(modules.get("3"), "items");
        List<?> project = listOf(modules.get("4"), "items");
        List<?> skill = listOf(modules.get("5"), "items");

        ResumeStyleConfig cfg = template == null ? null : template.getConfigJson();
        CssVars css = new CssVars(cfg);

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\"><style>");
        html.append("@page { size: A4; margin: 0; }");
        html.append("body{font-family:").append(css.fontFamily).append(";font-size:").append(css.fontSize)
                .append(";line-height:").append(css.lineHeight).append(";color:").append(css.textColor)
                .append(";background:").append(css.background).append(";margin:0;padding:0;"
                + "-webkit-print-color-adjust:exact;print-color-adjust:exact;}");
        html.append(".resume{padding:").append(css.marginTop).append(" ").append(css.marginRight)
                .append(" ").append(css.marginBottom).append(" ").append(css.marginLeft).append(";box-sizing:border-box;}");
        html.append(".h-name{margin:0 0 4px;font-size:24px;font-weight:700;color:").append(css.primary).append(";}");
        html.append(".h-title{font-size:15px;color:#666;margin-bottom:6px;}");
        html.append(".h-contact{font-size:12px;color:#888;}");
        html.append(".h-contact span{margin-right:12px;}");
        html.append(".summary{margin:0 0 16px;font-size:13px;color:#555;white-space:pre-wrap;}");
        html.append(".section{margin-bottom:16px;}");
        html.append(".s-title{margin:0 0 8px;font-size:").append(css.sectionTitleSize)
                .append(";font-weight:600;color:").append(css.sectionTitleColor)
                .append(";border-bottom:").append(css.sectionBorder).append(";padding-bottom:4px;}");
        html.append(".entry{margin-bottom:10px;}");
        html.append(".e-head{display:flex;justify-content:space-between;align-items:baseline;}");
        html.append(".e-name{font-weight:600;font-size:14px;color:#333;}");
        html.append(".e-date{font-size:12px;color:#999;}");
        html.append(".e-sub{font-size:13px;color:#666;margin-top:2px;}");
        html.append(".e-desc{margin:4px 0 0;font-size:13px;color:#555;white-space:pre-wrap;}");
        html.append(".e-tech{font-size:12px;color:").append(css.sectionTitleColor).append(";margin-top:3px;}");
        html.append(".e-list{margin:4px 0 0;padding-left:18px;font-size:13px;color:#555;}");
        html.append(".e-list li{margin-bottom:2px;}");
        html.append(".skill-cat{font-weight:600;font-size:13px;color:#333;margin-bottom:4px;}");
        html.append(".skill-row{display:flex;align-items:center;gap:10px;margin-bottom:4px;}");
        html.append(".skill-name{width:120px;font-size:13px;color:#444;}");
        html.append(".skill-bar{flex:1;height:6px;background:#eee;border-radius:3px;overflow:hidden;}");
        html.append(".skill-fill{height:100%;background:").append(css.primary).append(";border-radius:3px;}");
        // 求职意向 / 布局
        html.append(".h-intent{font-size:13px;color:#555;margin-bottom:6px;}");
        html.append(".banner{background:").append(css.headerBg).append(";color:#fff;padding:20px 24px;margin:0 0 16px;border-radius:6px;}");
        html.append(".banner .h-name{color:#fff;}");
        html.append(".banner .h-title,.banner .h-intent,.banner .h-contact{color:rgba(255,255,255,.85);}");
        html.append(".resume.sidebar{display:flex;padding:0!important;}");
        html.append(".sb-side{width:220px;flex-shrink:0;background:").append(css.headerBg)
                .append(";color:#fff;padding:22px 18px;box-sizing:border-box;}");
        html.append(".sb-side .h-name{color:#fff;}");
        html.append(".sb-side .h-title,.sb-side .h-intent,.sb-side .h-contact,.sb-side .summary,.sb-side .s-title{color:rgba(255,255,255,.9);}");
        html.append(".sb-side .s-title{border-bottom:1px solid rgba(255,255,255,.35);}");
        html.append(".sb-side .skill-bar{background:rgba(255,255,255,.3);}");
        html.append(".sb-side .skill-fill{background:#fff;}");
        html.append(".sb-side .e-name,.sb-side .skill-cat{color:#fff;}");
        html.append(".sb-main{flex:1;min-width:0;padding:22px 26px;box-sizing:border-box;}");
        html.append("</style></head><body>");

        String summary = str(basic.get("summary"));
        String summaryHtml = summary.isEmpty() ? "" : "<p class=\"summary\">" + summary + "</p>";
        String workHtml = section("工作经历", work, this::workEntry);
        String eduHtml = section("教育经历", edu, this::eduEntry);
        String projectHtml = section("项目经历", project, this::projectEntry);
        String skillHtml = skillSection(skill);
        String customHtml = customSection(listOf(modules.get("6"), "items"));

        if ("sidebar".equals(css.layoutType)) {
            // 侧边栏双栏：左栏（基本信息+技能+自定义），右栏（经历）
            html.append("<div class=\"resume sidebar\">");
            html.append("<div class=\"sb-side\">").append(headerHtml(basic))
                    .append(summaryHtml).append(skillHtml).append(customHtml).append("</div>");
            html.append("<div class=\"sb-main\">").append(workHtml).append(eduHtml).append(projectHtml).append("</div>");
            html.append("</div>");
        } else {
            html.append("<div class=\"resume\">");
            if ("banner".equals(css.layoutType)) {
                html.append("<div class=\"banner\">").append(headerHtml(basic)).append("</div>");
            } else {
                html.append(headerHtml(basic));
            }
            html.append(summaryHtml).append(workHtml).append(eduHtml).append(projectHtml)
                    .append(skillHtml).append(customHtml);
            html.append("</div>");
        }
        html.append("</body></html>");
        return html.toString();
    }

    private String headerHtml(Map<String, Object> basic) {
        String name = str(basic.get("name"));
        String title = str(basic.get("title"));
        if (name.isEmpty() && title.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        if (!name.isEmpty()) sb.append("<h1 class=\"h-name\">").append(name).append("</h1>");
        if (!title.isEmpty()) sb.append("<div class=\"h-title\">").append(title).append("</div>");
        sb.append(intentHtml(basic));
        sb.append(contactHtml(basic));
        return sb.toString();
    }

    private String intentHtml(Map<String, Object> basic) {
        Object it = basic.get("intent");
        Map<?, ?> intent = it instanceof Map<?, ?> m ? m : Map.of();
        StringBuilder sb = new StringBuilder();
        java.util.List<String> parts = new java.util.ArrayList<>();
        for (String k : new String[]{"position", "salary", "city", "status"}) {
            String v = str(intent.get(k));
            if (!v.isEmpty()) parts.add(v);
        }
        if (!parts.isEmpty()) {
            sb.append("<div class=\"h-intent\">").append(String.join(" · ", parts)).append("</div>");
        }
        return sb.toString();
    }

    private String contactHtml(Map<String, Object> basic) {
        StringBuilder sb = new StringBuilder("<div class=\"h-contact\">");
        String phone = str(basic.get("phone"));
        String email = str(basic.get("email"));
        String location = str(basic.get("location"));
        if (!phone.isEmpty()) sb.append("<span>").append(phone).append("</span>");
        if (!email.isEmpty()) sb.append("<span>").append(email).append("</span>");
        if (!location.isEmpty()) sb.append("<span>").append(location).append("</span>");
        sb.append("</div>");
        return sb.toString();
    }

    private String workEntry(Object o) {
        Map<?, ?> item = asMap(o);
        StringBuilder sb = new StringBuilder("<div class=\"entry\">")
                .append("<div class=\"e-head\"><span class=\"e-name\">").append(str(item.get("company")))
                .append("</span><span class=\"e-date\">").append(date(item.get("startDate")))
                .append(" ~ ").append(date(item.get("endDate"))).append("</span></div>");
        String position = str(item.get("position"));
        if (!position.isEmpty()) sb.append("<div class=\"e-sub\">").append(position).append("</div>");
        String desc = str(item.get("description"));
        if (!desc.isEmpty()) sb.append("<p class=\"e-desc\">").append(desc).append("</p>");
        sb.append(listHtml(item.get("achievements")));
        return sb.append("</div>").toString();
    }

    private String eduEntry(Object o) {
        Map<?, ?> item = asMap(o);
        StringBuilder sb = new StringBuilder("<div class=\"entry\">")
                .append("<div class=\"e-head\"><span class=\"e-name\">").append(str(item.get("school")))
                .append("</span><span class=\"e-date\">").append(date(item.get("startDate")))
                .append(" ~ ").append(date(item.get("endDate"))).append("</span></div>");
        String major = str(item.get("major"));
        String degree = str(item.get("degree"));
        if (!major.isEmpty() || !degree.isEmpty()) {
            sb.append("<div class=\"e-sub\">");
            if (!major.isEmpty()) sb.append(major);
            if (!degree.isEmpty()) sb.append(" · ").append(degree);
            sb.append("</div>");
        }
        String gpa = richText(item.get("gpa"));
        if (!gpa.isEmpty()) sb.append("<div class=\"e-desc\">").append(gpa).append("</div>");
        return sb.append("</div>").toString();
    }

    private String projectEntry(Object o) {
        Map<?, ?> item = asMap(o);
        StringBuilder sb = new StringBuilder("<div class=\"entry\">")
                .append("<div class=\"e-head\"><span class=\"e-name\">").append(str(item.get("name")))
                .append("</span>");
        String role = str(item.get("role"));
        if (!role.isEmpty()) sb.append("<span class=\"e-sub\">").append(role).append("</span>");
        sb.append("</div>");
        List<?> tech = listOf(item, "techStack");
        if (!tech.isEmpty()) sb.append("<div class=\"e-tech\">").append(join(tech)).append("</div>");
        sb.append(listHtml(item.get("highlights")));
        String url = str(item.get("url"));
        if (!url.isEmpty()) sb.append("<div class=\"e-tech\">").append(url).append("</div>");
        return sb.append("</div>").toString();
    }

    private String skillSection(List<?> items) {
        if (items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("<div class=\"section\"><h2 class=\"s-title\">专业技能</h2>");
        for (Object o : items) {
            Map<?, ?> item = asMap(o);
            String category = str(item.get("category"));
            if (!category.isEmpty()) sb.append("<div class=\"skill-cat\">").append(category).append("</div>");
            List<?> skills = listOf(item, "skills");
            for (Object s : skills) {
                Map<?, ?> sk = asMap(s);
                String name = str(sk.get("name"));
                if (name.isEmpty()) continue;
                int level = sk.get("level") instanceof Number n ? n.intValue() : 0;
                sb.append("<div class=\"skill-row\"><span class=\"skill-name\">").append(name)
                        .append("</span><div class=\"skill-bar\"><div class=\"skill-fill\" style=\"width:")
                        .append(Math.max(0, Math.min(100, level * 20))).append("%\"></div></div></div>");
            }
        }
        return sb.append("</div>").toString();
    }

    /** 自定义区块（标题 + 富文本内容） */
    private String customSection(List<?> items) {
        if (items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("<div class=\"section\"><h2 class=\"s-title\">自定义</h2>");
        for (Object o : items) {
            Map<?, ?> item = asMap(o);
            if (item.isEmpty()) continue;
            String title = str(item.get("title"));
            String content = richText(item.get("content"));
            if (title.isEmpty() && content.isEmpty()) continue;
            sb.append("<div class=\"entry\">");
            if (!title.isEmpty()) sb.append("<div class=\"e-name\">").append(title).append("</div>");
            if (!content.isEmpty()) sb.append("<div class=\"e-desc\">").append(content).append("</div>");
            sb.append("</div>");
        }
        return sb.append("</div>").toString();
    }

    private String section(String title, List<?> items, java.util.function.Function<Object, String> renderer) {
        if (items.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("<div class=\"section\"><h2 class=\"s-title\">")
                .append(title).append("</h2>");
        for (Object o : items) {
            if (asMap(o).isEmpty()) continue;
            sb.append(renderer.apply(o));
        }
        return sb.append("</div>").toString();
    }

    private String listHtml(Object value) {
        List<?> list = listOf(value);
        if (list.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("<ul class=\"e-list\">");
        for (Object o : list) {
            String s = str(o);
            if (!s.isEmpty()) sb.append("<li>").append(s).append("</li>");
        }
        return sb.append("</ul>").toString();
    }

    // ==================== 工具方法 ====================

    /** 渲染 PDF：Playwright 无头 Chromium 打印 A4 */
    private byte[] renderPdf(String html) {
        try (Playwright playwright = Playwright.create()) {
            try (Browser browser = playwright.chromium().launch(
                    new BrowserType.LaunchOptions().setHeadless(true))) {
                Page page = browser.newPage();
                page.setContent(html);
                byte[] pdf = page.pdf(new Page.PdfOptions()
                        .setFormat("A4")
                        .setPrintBackground(true)
                        .setMargin(new Margin()
                                .setTop("0").setRight("0").setBottom("0").setLeft("0")));
                log.info("PDF 导出成功，大小 {} 字节", pdf.length);
                return pdf;
            }
        } catch (Exception e) {
            log.error("PDF 导出失败", e);
            throw new BaseException("PDF 导出失败，请确认已安装 Playwright 浏览器（playwright install chromium）", 500);
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    private static List<?> listOf(Map<?, ?> module, String key) {
        return module == null ? List.of() : listOf(module.get(key));
    }

    private static List<?> listOf(Object value) {
        return value instanceof List<?> l ? l : List.of();
    }

    private static String str(Object o) {
        return o == null ? "" : escapeHtml(String.valueOf(o));
    }

    private static String date(Object o) {
        return o == null ? "" : escapeHtml(String.valueOf(o));
    }

    private static String join(List<?> list) {
        return list.stream().map(String::valueOf).reduce((a, b) -> a + " · " + b).orElse("");
    }

    private static String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    /**
     * 富文本内容渲染：若为富文本 HTML 则净化后原样输出；否则按纯文本转义。
     * 净化：移除 script/style/iframe 及 on* 事件属性，避免导出 PDF 注入脚本。
     */
    private static String richText(Object o) {
        if (o == null) return "";
        String s = String.valueOf(o);
        if (s.isEmpty()) return "";
        boolean rich = s.contains("<b") || s.contains("<i") || s.contains("<u")
                || s.contains("<ul") || s.contains("<ol") || s.contains("<a") || s.contains("<br");
        if (!rich) return escapeHtml(s);
        s = s.replaceAll("(?is)<script\\b[^>]*>.*?</script>", "")
                .replaceAll("(?is)<style\\b[^>]*>.*?</style>", "")
                .replaceAll("(?is)<iframe\\b[^>]*>.*?</iframe>", "")
                .replaceAll("(?is)<(object|embed|form|input|button)\\b[^>]*>.*?</\\1>", "");
        s = s.replaceAll("(?is)\\son\\w+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)", "");
        return s;
    }

    /** 模板 configJson → 内联 CSS 值（缺失时回退默认） */
    private static final class CssVars {
        final String fontFamily;
        final String fontSize;
        final double lineHeight;
        final String textColor;
        final String background;
        final String primary;
        final String sectionTitleColor;
        final String sectionTitleSize;
        final String sectionBorder;
        final String marginTop;
        final String marginBottom;
        final String marginLeft;
        final String marginRight;
        final String layoutType;
        final String headerBg;

        CssVars(ResumeStyleConfig cfg) {
            ResumeStyleConfig.Font font = cfg == null ? null : cfg.getFont();
            ResumeStyleConfig.Colors colors = cfg == null ? null : cfg.getColors();
            ResumeStyleConfig.Layout layout = cfg == null ? null : cfg.getLayout();
            ResumeStyleConfig.Section section = cfg == null ? null : cfg.getSection();

            fontFamily = or(font == null ? null : font.getFamily(), "'PingFang SC', 'Microsoft YaHei', sans-serif");
            fontSize = or(font == null ? null : font.getSize(), "14px");
            lineHeight = font == null || font.getLineHeight() == null ? 1.6 : font.getLineHeight();
            textColor = or(colors == null ? null : colors.getText(), "#333333");
            background = or(colors == null ? null : colors.getBackground(), "#ffffff");
            primary = or(colors == null ? null : colors.getPrimary(), "#1f4e79");
            sectionTitleColor = or(colors == null ? null : colors.getSectionTitle(), primary);
            sectionTitleSize = or(section == null ? null : section.getTitleFontSize(), "16px");
            sectionBorder = or(section == null ? null : section.getTitleBorderBottom(), "2px solid " + primary);
            marginTop = or(layout == null ? null : layout.getMarginTop(), "20mm");
            marginBottom = or(layout == null ? null : layout.getMarginBottom(), "15mm");
            marginLeft = or(layout == null ? null : layout.getMarginLeft(), "20mm");
            marginRight = or(layout == null ? null : layout.getMarginRight(), "20mm");
            String lt = cfg == null ? null : cfg.getLayoutType();
            layoutType = lt == null || lt.isBlank() ? "classic" : lt;
            headerBg = or(colors == null ? null : colors.getHeaderBg(), primary);
        }

        private static String or(String v, String def) {
            return v == null || v.isBlank() ? def : v;
        }
    }
}
