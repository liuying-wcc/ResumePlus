package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 正式简历正文模块原子排序请求体（携带 resume.version 乐观锁基线）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContentOrderDTO {

    /** 除 BASIC 外的全部正文模块 ID（目标顺序） */
    private List<Long> ids;

    /** 当前正式简历版本基线（resume.version，必填） */
    private Long version;
}
