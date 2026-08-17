package com.wcc.pojo.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.wcc.pojo.enums.MsgStatusEnum;
import com.wcc.pojo.enums.MsgTypeEnum;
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
@TableName("msg_inbox")
public class MsgInbox implements Serializable {

    @TableId(type = IdType.AUTO )
    private Long id;

    private String conversationId;

    private MsgTypeEnum msgType;

    private Long senderId;

    private Long receiverId;

    private String title;

    private String content;

    private byte isRead;

    private MsgStatusEnum msgStatus;

    private LocalDateTime createTime;

    private Long createUser;

    private byte isDeleted;

}
