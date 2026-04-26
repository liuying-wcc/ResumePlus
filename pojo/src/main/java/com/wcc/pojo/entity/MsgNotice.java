package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wcc.pojo.enums.NoticeTypeEnum;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("msg_notice")
public class MsgNotice implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private Long userId;

    private NoticeTypeEnum noticeType;

    private int unreadCount;

    private LocalDateTime updateTime;

    private byte isDeleted;

}
