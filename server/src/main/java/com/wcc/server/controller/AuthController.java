package com.wcc.server.controller;

import com.google.code.kaptcha.Producer;
import com.wcc.common.result.Result;
import com.wcc.pojo.dto.LoginDTO;
import com.wcc.pojo.vo.LoginVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import javax.imageio.ImageIO;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.awt.image.BufferedImage;
import java.io.IOException;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {

    private final Producer defaultKaptcha;

    @GetMapping("/captcha")
    public void captcha(HttpServletResponse response, HttpSession session) throws IOException {

        response.setDateHeader("Expires",0);
        response.setHeader("Cache-Control","no-store,no-cache,must-revalidate");
        response.addHeader("Cache-Control","post-check=0,pre-check=0");
        response.setHeader("Pragma","no-cache");
        response.setContentType("image/jpeg");

        String captchaText = defaultKaptcha.createText();
        BufferedImage captchaImage = defaultKaptcha.createImage(captchaText);

        // 3. 将验证码文本存入Session，用于登录时校验
        session.setAttribute("captcha", captchaText);

        log.info("验证码是:{}",captchaText);

        // 4. 将图片输出到响应流
        ImageIO.write(captchaImage, "jpg", response.getOutputStream());

    }


}
