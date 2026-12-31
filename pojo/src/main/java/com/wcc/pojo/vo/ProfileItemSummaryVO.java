package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Map;

/**
 * 基础简历素材汇总统计视图（供首页概览卡片与基础简历侧栏使用）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileItemSummaryVO implements Serializable {

    private long total;

    private Map<String, Long> counts;
}
