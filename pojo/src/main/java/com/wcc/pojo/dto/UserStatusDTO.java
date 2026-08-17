package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 用户冻结/解冻请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserStatusDTO {

    /** 目标状态（0冻结/1启用） */
    private Integer status;
}
