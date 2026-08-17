package com.wcc.pojo.config;

import lombok.Data;

import java.io.Serializable;

/**
 * 模板样式配置（对应 template.config_json）
 * <p>
 * 存储 CSS 变量，前端注入预览容器实现一键换肤。
 */
@Data
public class ResumeStyleConfig implements Serializable {

    /** 字体 */
    private Font font;

    /** 颜色 */
    private Colors colors;

    /** 页边距 */
    private Layout layout;

    /** 布局类型（classic=经典单栏 / sidebar=侧边栏双栏 / banner=顶部横幅），默认 classic */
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
}
