package com.wcc.pojo.config;

import lombok.Data;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 模板样式配置（对应 template.config_json）
 * <p>
 * 存储 CSS 变量，前端注入预览容器实现一键换肤。
 */
@Data
@JsonIgnoreProperties({"skillStyle"})
public class ResumeStyleConfig implements Serializable {

    /** 配置合同版本；发生不兼容结构变更时才递增。 */
    private Integer schemaVersion;
    private String templateKey;
    private String description;
    private String audience;
    private String headerStyle;
    private String sectionStyle;
    private List<Integer> sectionOrder;
    private Map<String, List<Integer>> regions;
    private Spacing spacing;
    /** 布局专属扩展，公共合同之外的参数集中于此。 */
    private Map<String, Object> options;

    /** 字体 */
    private Font font;

    /** 颜色 */
    private Colors colors;

    /** 页边距 */
    private Layout layout;

    /** 注册布局标识：single / sidebar / editorial / timeline。 */
    private String layoutType;

    /** 区块标题样式 */
    private Section section;

    @Data
    public static class Font {
        /** 字体族 */
        private String family;
        /** 正文字号 */
        private String size;
        /** 行高 */
        private Double lineHeight;
    }

    @Data
    public static class Colors {
        private String muted;
        private String headerText;
        private String subtle;
        private String border;
        /** 主色 */
        private String primary;
        /** 正文色 */
        private String text;
        /** 背景色 */
        private String background;
        /** 区块标题色 */
        private String sectionTitle;
        /** 侧栏/横幅背景色（sidebar/banner 布局，默认取 primary） */
        private String headerBg;
    }

    @Data
    public static class Layout {
        private String marginTop;
        private String marginBottom;
        private String marginLeft;
        private String marginRight;
    }

    @Data
    public static class Section {
        /** 区块标题字号 */
        private String titleFontSize;
        /** 区块标题下边框 */
        private String titleBorderBottom;
    }

    @Data
    public static class Spacing {
        private String sectionGap;
        private String entryGap;
    }
}
