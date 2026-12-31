package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 私人岗位求职进度状态更新请求体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class JobStatusDTO {

    /** 目标求职进度编码（对应 JobStatusEnum.value） */
    private String status;
}
