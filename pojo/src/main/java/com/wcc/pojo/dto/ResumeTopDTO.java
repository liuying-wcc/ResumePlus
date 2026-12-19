package com.wcc.pojo.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 本人简历置顶/取消置顶 DTO
 */
@Data
public class ResumeTopDTO implements Serializable {

    /** 是否置顶（true=置顶, false=取消置顶） */
    private Boolean isTop;
}
