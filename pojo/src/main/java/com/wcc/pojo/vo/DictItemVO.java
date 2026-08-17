package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 字典项（/common/dicts 返回给前端渲染下拉）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DictItemVO implements Serializable {

    /** 字典键 */
    private String code;

    /** 字典值（显示文本） */
    private String label;
}
