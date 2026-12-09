package com.wcc.pojo.dto;

import lombok.Data;

/** 手机：0 隐藏、1 仅认证企业、2 所有人；地址：0 隐藏、1 城市、2 详细。 */
@Data
public class ResumePrivacyDTO {
    private Integer phoneVisible;
    private Integer addressVisible;
}
