package com.wcc.pojo.vo;

import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 通用分页返回体（与 API 文档格式保持一致）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<T> {

    /** 当前页数据 */
    private List<T> records;

    /** 总条数 */
    private long total;

    /** 当前页码 */
    private long page;

    /** 每页条数 */
    private long pageSize;

    /**
     * 从 MyBatis-Plus 分页对象 + 已转换的 VO 列表构建
     */
    public static <T> PageResult<T> of(IPage<?> p, List<T> records) {
        return PageResult.<T>builder()
                .records(records)
                .total(p.getTotal())
                .page(p.getCurrent())
                .pageSize(p.getSize())
                .build();
    }
}
