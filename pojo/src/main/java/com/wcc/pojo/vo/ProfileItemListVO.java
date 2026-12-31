package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 基础简历素材列表响应视图
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileItemListVO implements Serializable {

    private List<ProfileItemVO> items;
}
