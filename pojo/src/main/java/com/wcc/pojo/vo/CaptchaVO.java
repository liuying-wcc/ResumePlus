package com.wcc.pojo.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 验证码响应 VO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CaptchaVO {

    /** 验证码 key（登录/注册时提交） */
    private String captchaKey;

    /** base64 图片，可直接用于 <img src> */
    private String captchaImage;
}
