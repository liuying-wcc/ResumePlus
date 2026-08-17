package com.wcc.pojo.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 职位上下架请求体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class JobStatusDTO {

    /** 职位状态（0下架/1招聘中/2暂停） */
    private Integer status;
}
