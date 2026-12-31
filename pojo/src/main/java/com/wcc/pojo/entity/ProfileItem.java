package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 基础简历素材实体（对应 profile_item 表；物理删除，与正式简历独立）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "profile_item", autoResultMap = true)
public class ProfileItem implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属用户 ID（本机所有者） */
    private Long userId;

    /** 素材分类编码（对应 ProfileCategoryEnum.key） */
    private String itemType;

    /** 素材内容 JSON（与正式简历九大模块字段同构） */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> itemData;

    /** 来源类型（manual / mcp） */
    private String sourceType;

    /** 来源补充信息 JSON（手录为空，外部提炼记录依据，不进入正式稿） */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> sourceDetail;

    /** 同分类内展示排序 */
    private Integer sortOrder;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
