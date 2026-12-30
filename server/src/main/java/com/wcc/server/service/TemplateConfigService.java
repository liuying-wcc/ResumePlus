package com.wcc.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import com.wcc.pojo.config.ResumeStyleConfig;
import com.wcc.pojo.enums.ModuleTypeEnum;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 简历模板样式配置合同校验（路线 B 九大标准模块 + 自定义模块）。
 * 合法模块编号统一来自 {@link ModuleTypeEnum#contentModuleCodes()}，能力目录以 catalog.json 为准。
 */
@Service
public class TemplateConfigService {

    private static final List<Integer> CONTENT_MODULES = ModuleTypeEnum.contentModuleCodes();
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{3}([0-9a-fA-F]{3})?");
    private static final Pattern LENGTH = Pattern.compile("(\\d+(?:\\.\\d+)?)(px|pt|mm|rem|em|%)?");

    private final ObjectMapper mapper;
    private final JsonNode catalog;

    public TemplateConfigService(ObjectMapper mapper) throws IOException {
        this.mapper = mapper;
        try (var stream = new ClassPathResource("templates/catalog.json").getInputStream()) {
            this.catalog = mapper.readTree(stream);
        }
    }

    public ResumeStyleConfig normalize(ResumeStyleConfig source) {
        ObjectNode config = catalog.path("defaults").deepCopy();
        if (source != null) {
            merge(config, mapper.valueToTree(source));
        }
        config.remove("skillStyle");

        validateCapabilities(config);
        normalizeSectionOrderAndRegions(config);
        validateColorsAndTypography(config);
        validateOptions(config);

        return mapper.convertValue(config, ResumeStyleConfig.class);
    }

    private void validateCapabilities(ObjectNode config) {
        validateChoice(config, "layoutType", "layouts");
        validateChoice(config, "headerStyle", "headers");
        validateChoice(config, "sectionStyle", "sections");
    }

    private void normalizeSectionOrderAndRegions(ObjectNode config) {
        List<Integer> order = parseModuleIds(config.path("sectionOrder"));
        for (Integer code : CONTENT_MODULES) {
            if (!order.contains(code)) {
                order.add(code);
            }
        }
        config.set("sectionOrder", mapper.valueToTree(order));

        List<Integer> sidebar = parseModuleIds(config.path("regions").path("sidebar"));
        List<Integer> main = parseModuleIds(config.path("regions").path("main"));
        if (!Collections.disjoint(sidebar, main)) {
            fail("同一个内容模块不能同时出现在侧栏和主栏");
        }
        // 内容模块统一按 sectionOrder 排布于主栏，侧栏仅承载基本信息。
        config.set("regions", mapper.valueToTree(Map.of("sidebar", List.of(), "main", order)));
    }

    private void validateColorsAndTypography(ObjectNode config) {
        config.path("colors").fields().forEachRemaining(entry -> {
            if (!COLOR.matcher(entry.getValue().asText()).matches()) {
                fail("模板颜色必须为十六进制颜色值");
            }
        });

        var fontSize = LENGTH.matcher(config.path("font").path("size").asText());
        if (!fontSize.matches() || !("px".equals(fontSize.group(2)) || "pt".equals(fontSize.group(2)))) {
            fail("正文字号格式无效");
        }
        double pixels = Double.parseDouble(fontSize.group(1)) * ("pt".equals(fontSize.group(2)) ? 4.0 / 3 : 1);
        JsonNode fontLimits = catalog.path("rendering").path("bodyFontPixels");
        if (pixels < fontLimits.path("min").asDouble(12) || pixels > fontLimits.path("max").asDouble(24)) {
            fail("正文字号超出范围");
        }

        double lineHeight = config.path("font").path("lineHeight").asDouble();
        if (lineHeight < 1.2 || lineHeight > 2.2) {
            fail("行高应为 1.2 至 2.2");
        }

        config.path("layout").fields().forEachRemaining(e -> checkLength(e.getValue(), 0, 28, Set.of("mm")));
        checkLength(config.path("section").path("titleFontSize"), 14, 22, Set.of("px", "pt"));
        config.path("spacing").fields().forEachRemaining(e -> checkLength(e.getValue(), 4, 40, Set.of("px")));
    }

    private void validateOptions(ObjectNode config) {
        JsonNode options = config.path("options");
        JsonNode sidebarWidth = options.path("sidebarWidth");
        if (!sidebarWidth.isMissingNode()) {
            checkLength(sidebarWidth, 24, 38, Set.of("%"));
        }
        if (options.has("gradientEnd") && !COLOR.matcher(options.path("gradientEnd").asText()).matches()) {
            fail("渐变颜色必须为十六进制颜色值");
        }
        if (options.has("photoPosition")
                && !Set.of("none", "left", "right", "center").contains(options.path("photoPosition").asText())) {
            fail("照片位置无效");
        }
        if (options.has("photoShape")
                && !Set.of("circle", "square").contains(options.path("photoShape").asText())) {
            fail("照片形状无效");
        }
        if (options.has("labelLanguage")
                && !Set.of("zh", "en").contains(options.path("labelLanguage").asText())) {
            fail("模板语言无效");
        }
        if (!options.has("renderVersion")) {
            return;
        }
        int version = options.path("renderVersion").asInt(-1);
        if (version != 1 && version != 2) {
            fail("不支持的渲染版本");
        }
        if (version == 2) {
            for (var pair : Map.of("headerVariant", "headers", "sectionVariant", "sections", "entryVariant", "entries").entrySet()) {
                boolean found = false;
                for (JsonNode candidate : catalog.path("rendering").path(pair.getValue())) {
                    if (candidate.asText().equals(options.path(pair.getKey()).asText())) {
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    fail("不支持的模板展示组件：" + pair.getKey());
                }
            }
            var rules = catalog.path("rendering").path("tokens");
            rules.fields().forEachRemaining(e -> {
                JsonNode value = options.path("tokens").path(e.getKey());
                if (!value.isMissingNode() && (!value.isNumber()
                        || value.asDouble() < e.getValue().path("min").asDouble()
                        || value.asDouble() > e.getValue().path("max").asDouble())) {
                    fail("排版参数无效：" + e.getKey());
                }
            });
        }
    }

    private void validateChoice(JsonNode config, String field, String capability) {
        for (JsonNode value : catalog.path("capabilities").path(capability)) {
            if (value.asText().equals(config.path(field).asText())) {
                return;
            }
        }
        fail("不支持的模板配置：" + field);
    }

    private List<Integer> parseModuleIds(JsonNode values) {
        if (!values.isArray()) {
            fail("模块顺序必须是数组");
        }
        List<Integer> result = new ArrayList<>();
        for (JsonNode value : values) {
            int type = value.asInt(-1);
            if (!value.isIntegralNumber() || !CONTENT_MODULES.contains(type) || result.contains(type)) {
                fail("模块编号无效或重复");
            }
            result.add(type);
        }
        return result;
    }

    private void checkLength(JsonNode value, double min, double max, Set<String> units) {
        var match = LENGTH.matcher(value.asText());
        if (!match.matches()) {
            fail("模板尺寸格式不正确");
        }
        double amount = Double.parseDouble(match.group(1));
        if (amount < min || amount > max || !units.contains(match.group(2))) {
            fail("模板尺寸超出允许范围");
        }
    }

    public static void merge(ObjectNode target, JsonNode patch) {
        patch.fields().forEachRemaining(entry -> {
            if (entry.getValue().isNull()) return;
            if (entry.getValue().isObject() && target.path(entry.getKey()).isObject()) {
                merge((ObjectNode) target.get(entry.getKey()), entry.getValue());
            } else {
                target.set(entry.getKey(), entry.getValue());
            }
        });
    }

    private static void fail(String message) {
        throw new BaseException(ErrorCode.INVALID_ARGUMENT, message);
    }
}
