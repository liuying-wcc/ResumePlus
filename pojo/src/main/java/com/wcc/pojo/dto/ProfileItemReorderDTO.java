package com.wcc.pojo.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 基础简历同分类原子批量重排请求体
 */
@Data
public class ProfileItemReorderDTO implements Serializable {

    /** 素材分类编码（不含单例 info） */
    private String category;

    /** 目标顺序下的全部素材 ID 列表 */
    private List<Long> ids;
}
