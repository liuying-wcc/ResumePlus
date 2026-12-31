package com.wcc.pojo.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.Map;

/**
 * 基础简历素材保存请求体（新增 / 编辑共用）
 */
@Data
public class ProfileItemSaveDTO implements Serializable {

    /** 素材分类编码（info / summary / education / work / intern / project / skills / honors / opensource） */
    private String category;

    /** 素材字段内容（与正式简历对应模块结构同构） */
    private Map<String, Object> data;
}
