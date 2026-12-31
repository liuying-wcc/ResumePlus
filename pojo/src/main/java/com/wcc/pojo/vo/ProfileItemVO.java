package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 单条基础简历素材视图
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProfileItemVO implements Serializable {

    private Long id;

    private String category;

    private Map<String, Object> data;

    private Integer sortOrder;

    private String sourceType;

    private LocalDateTime updatedAt;
}
