package com.wcc.server.service;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.enums.ProfileCategoryEnum;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 基础简历九大分类字段校验与白名单清洗器（严格对齐路线 B 统一契约，确保选材零转换器）。
 */
@Component
public class ProfileItemValidator {

    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");
    private static final Pattern YEAR_MONTH = Pattern.compile("^\\d{4}\\.\\d{2}$");

    public ProfileCategoryEnum requireCategory(String raw) {
        return ProfileCategoryEnum.fromKey(raw == null ? null : raw.trim())
                .orElseThrow(() -> new BaseException(ErrorCode.INVALID_ARGUMENT, "不支持的素材分类"));
    }

    public Map<String, Object> validateAndClean(ProfileCategoryEnum category, Map<String, Object> raw) {
        if (raw == null) {
            throw invalid("素材内容不能为空");
        }
        return switch (category) {
            case INFO -> cleanInfo(raw);
            case SUMMARY -> cleanRichOnly(raw, "请填写个人总结正文");
            case HONORS -> cleanRichOnly(raw, "请填写荣誉与证书内容");
            case SKILLS -> cleanSkill(raw);
            case EDUCATION -> cleanEducation(raw);
            case WORK, INTERN -> cleanExperience(raw);
            case PROJECT -> cleanProject(raw);
            case OPENSOURCE -> cleanOpensource(raw);
        };
    }

    private Map<String, Object> cleanInfo(Map<String, Object> raw) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", text(raw.get("name"), 50, "姓名"));
        out.put("city", text(raw.get("city"), 60, "现居城市"));
        out.put("phone", text(raw.get("phone"), 40, "手机号码"));
        out.put("email", text(raw.get("email"), 100, "邮箱"));
        return out;
    }

    private Map<String, Object> cleanRichOnly(Map<String, Object> raw, String missingMsg) {
        String content = richHtml(raw.get("content"), 20000, missingMsg);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("content", content);
        return out;
    }

    private Map<String, Object> cleanSkill(Map<String, Object> raw) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", text(raw.get("name"), 80, "技能名称"));
        out.put("content", richHtml(raw.get("content"), 20000, "请填写专业技能正文"));
        return out;
    }

    private Map<String, Object> cleanEducation(Map<String, Object> raw) {
        String school = requiredText(raw.get("school"), 100, "请填写学校名称", "学校名称");
        String major = requiredText(raw.get("major"), 100, "请填写专业名称", "专业名称");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("school", school);
        out.put("major", major);
        out.put("degree", text(raw.get("degree"), 40, "学历"));
        out.put("studyType", text(raw.get("studyType"), 40, "学习形式"));
        out.put("startDate", yearMonth(raw.get("startDate"), "入学年月"));
        out.put("endDate", yearMonth(raw.get("endDate"), "毕业年月"));
        out.put("expectedGraduation", Boolean.TRUE.equals(raw.get("expectedGraduation")));
        out.put("gpa", text(raw.get("gpa"), 40, "GPA"));
        out.put("rank", text(raw.get("rank"), 60, "专业排名"));
        out.put("courses", text(raw.get("courses"), 500, "主修课程"));
        return out;
    }

    private Map<String, Object> cleanExperience(Map<String, Object> raw) {
        String company = requiredText(raw.get("company"), 120, "请填写公司名称", "公司名称");
        String role = requiredText(raw.get("role"), 100, "请填写职位名称", "职位名称");
        boolean isCurrent = Boolean.TRUE.equals(raw.get("isCurrent"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("company", company);
        out.put("role", role);
        out.put("department", text(raw.get("department"), 100, "部门"));
        out.put("startDate", yearMonth(raw.get("startDate"), "开始年月"));
        out.put("endDate", isCurrent ? "" : yearMonth(raw.get("endDate"), "结束年月"));
        out.put("isCurrent", isCurrent);
        out.put("techStack", cleanTechStack(raw.get("techStack")));
        out.put("bullets", cleanBulletList(raw.get("bullets"), "职责与成果"));
        return out;
    }

    private Map<String, Object> cleanProject(Map<String, Object> raw) {
        String name = requiredText(raw.get("name"), 120, "请填写项目名称", "项目名称");
        boolean isCurrent = Boolean.TRUE.equals(raw.get("isCurrent"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", name);
        out.put("role", text(raw.get("role"), 100, "担任角色"));
        out.put("startDate", yearMonth(raw.get("startDate"), "开始年月"));
        out.put("endDate", isCurrent ? "" : yearMonth(raw.get("endDate"), "结束年月"));
        out.put("isCurrent", isCurrent);
        out.put("link", optionalUrl(raw.get("link"), "项目链接"));
        out.put("techStack", cleanTechStack(raw.get("techStack")));
        out.put("description", text(raw.get("description"), 5000, "项目描述"));
        out.put("highlights", cleanBulletList(raw.get("highlights"), "项目亮点"));
        return out;
    }

    private Map<String, Object> cleanOpensource(Map<String, Object> raw) {
        String projectName = requiredText(raw.get("projectName"), 120, "请填写项目名称", "项目名称");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("projectName", projectName);
        out.put("date", yearMonth(raw.get("date"), "贡献时间"));
        out.put("projectUrl", optionalUrl(raw.get("projectUrl"), "项目链接"));
        out.put("contributionUrl", optionalUrl(raw.get("contributionUrl"), "贡献链接"));
        out.put("description", richHtml(raw.get("description"), 20000, "请填写贡献描述"));
        return out;
    }

    private List<String> cleanTechStack(Object raw) {
        if (raw == null) return List.of();
        if (!(raw instanceof List<?> list)) {
            throw invalid("技术栈格式不正确");
        }
        Set<String> cleaned = new LinkedHashSet<>();
        for (Object elem : list) {
            if (elem == null) continue;
            if (!(elem instanceof String str)) {
                throw invalid("技术栈标签必须为文本");
            }
            String tag = str.trim();
            if (tag.isEmpty()) continue;
            if (tag.length() > 40) {
                throw invalid("单个技术栈标签不能超过 40 个字符");
            }
            cleaned.add(tag);
            if (cleaned.size() > 30) {
                throw invalid("技术栈标签最多填写 30 项");
            }
        }
        return new ArrayList<>(cleaned);
    }

    private List<Map<String, Object>> cleanBulletList(Object raw, String fieldLabel) {
        if (raw == null) return List.of();
        if (!(raw instanceof List<?> list)) {
            throw invalid(fieldLabel + "格式不正确");
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object elem : list) {
            if (!(elem instanceof Map<?, ?> map)) {
                throw invalid(fieldLabel + "条目格式不正确");
            }
            Object contentObj = map.get("content");
            String content = contentObj == null ? "" : String.valueOf(contentObj);
            if (stripHtml(content).isEmpty()) {
                continue;
            }
            if (content.length() > 10000) {
                throw invalid(fieldLabel + "单条内容过长");
            }
            Object idObj = map.get("id");
            String id = (idObj instanceof String s && !s.trim().isEmpty())
                    ? s.trim()
                    : "item-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            if (id.length() > 64) {
                id = id.substring(0, 64);
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", id);
            item.put("content", content);
            result.add(item);
            if (result.size() > 40) {
                throw invalid(fieldLabel + "最多添加 40 条");
            }
        }
        return result;
    }

    private static String text(Object value, int maxLen, String label) {
        if (value == null) return "";
        if (!(value instanceof String str)) {
            throw invalid(label + "格式不正确");
        }
        String trimmed = str.trim();
        if (trimmed.length() > maxLen) {
            throw invalid(label + "不能超过 " + maxLen + " 个字符");
        }
        return trimmed;
    }

    private static String requiredText(Object value, int maxLen, String missingMsg, String label) {
        String trimmed = text(value, maxLen, label);
        if (trimmed.isEmpty()) {
            throw invalid(missingMsg);
        }
        return trimmed;
    }

    private static String richHtml(Object value, int maxLen, String missingMsg) {
        if (value == null) {
            throw invalid(missingMsg);
        }
        if (!(value instanceof String html)) {
            throw invalid("富文本格式不正确");
        }
        if (html.length() > maxLen) {
            throw invalid("富文本内容不能超过 " + maxLen + " 字符");
        }
        if (stripHtml(html).isEmpty()) {
            throw invalid(missingMsg);
        }
        return html;
    }

    private static String yearMonth(Object value, String label) {
        String trimmed = text(value, 16, label);
        if (trimmed.isEmpty()) return "";
        if (!YEAR_MONTH.matcher(trimmed).matches()) {
            throw invalid(label + "须为 YYYY.MM 格式");
        }
        return trimmed;
    }

    private static String optionalUrl(Object value, String label) {
        String url = text(value, 1024, label);
        if (url.isEmpty()) return "";
        try {
            URI uri = URI.create(url);
            if (uri.getHost() == null || uri.getUserInfo() != null
                    || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            throw invalid(label + "请填写有效的 HTTP 或 HTTPS 链接");
        }
        return url;
    }

    private static String stripHtml(String html) {
        if (html == null || html.isEmpty()) return "";
        return HTML_TAG.matcher(html).replaceAll(" ")
                .replace("&nbsp;", " ")
                .trim();
    }

    private static BaseException invalid(String msg) {
        return new BaseException(ErrorCode.INVALID_ARGUMENT, msg);
    }
}
