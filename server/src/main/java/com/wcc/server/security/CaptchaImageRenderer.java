package com.wcc.server.security;

import com.wcc.common.exception.BaseException;
import com.wcc.common.result.ErrorCode;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.QuadCurve2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Paper & Pine 风格 2× 高清图形验证码绘制器（JDK 原生 Graphics2D，无第三方依赖）。
 * 输出 264×92 PNG（前端按 132×46 渲染，清晰无锯齿），字符集去除 0/O/1/I/l 易混字符。
 */
@Component
public class CaptchaImageRenderer {

    public record CaptchaResult(String code, String dataUri) {}

    private static final int WIDTH = 264;
    private static final int HEIGHT = 92;
    private static final int CODE_LENGTH = 4;
    private static final char[] ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray();

    private static final Color BG_START = new Color(0xE8, 0xF0, 0xE9);
    private static final Color BG_END = new Color(0xF1, 0xF5, 0xEE);
    private static final Color CURVE_PRIMARY = new Color(0xB8, 0xC6, 0xBC);
    private static final Color CURVE_SECONDARY = new Color(0xCD, 0xD8, 0xCF);
    private static final Color DOT_COLOR = new Color(0x9E, 0xB2, 0xA6, 110);
    private static final Color[] INK_PALETTE = {
            new Color(0x18, 0x3D, 0x36),
            new Color(0x20, 0x52, 0x45),
            new Color(0x25, 0x64, 0x51),
            new Color(0x1D, 0x47, 0x3E)
    };

    private static final String[] FONT_FAMILIES = {"Segoe UI", "Arial", Font.SANS_SERIF};

    private final SecureRandom random = new SecureRandom();

    public CaptchaResult render() {
        String code = generateCode();
        BufferedImage image = drawImage(code);
        return new CaptchaResult(code, toPngDataUri(image));
    }

    private String generateCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(ALPHABET[random.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }

    private BufferedImage drawImage(String code) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

            // 1. 柔和浅松绿渐变背景
            g.setPaint(new GradientPaint(0, 0, BG_START, WIDTH, HEIGHT, BG_END));
            g.fillRect(0, 0, WIDTH, HEIGHT);

            // 2. 两条低对比干扰弧线 + 少量微粒噪点（美观且兼顾基础防识别）
            drawCurve(g, CURVE_PRIMARY, 2.6f, 14, 72, 250, 26);
            drawCurve(g, CURVE_SECONDARY, 2.0f, 18, 28, 246, 68);
            drawSubtleDots(g);

            // 3. 逐字微旋转绘制深松绿粗体字符
            int slotWidth = (WIDTH - 48) / CODE_LENGTH;
            for (int i = 0; i < CODE_LENGTH; i++) {
                String ch = String.valueOf(code.charAt(i));
                int fontSize = 44 + random.nextInt(5);
                Font font = new Font(FONT_FAMILIES[i % FONT_FAMILIES.length], Font.BOLD, fontSize);
                g.setFont(font);
                g.setColor(INK_PALETTE[random.nextInt(INK_PALETTE.length)]);

                FontMetrics metrics = g.getFontMetrics(font);
                int charWidth = metrics.stringWidth(ch);
                double centerX = 24 + slotWidth * i + slotWidth / 2.0 + (random.nextInt(7) - 3);
                double centerY = HEIGHT / 2.0 + (random.nextInt(10) - 5);
                double angle = Math.toRadians(random.nextInt(25) - 12);

                AffineTransform saved = g.getTransform();
                g.rotate(angle, centerX, centerY);
                float drawX = (float) (centerX - charWidth / 2.0);
                float drawY = (float) (centerY + (metrics.getAscent() - metrics.getDescent()) / 2.0);
                g.drawString(ch, drawX, drawY);
                g.setTransform(saved);
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    private void drawCurve(Graphics2D g, Color color, float strokeWidth,
                           int startX, int startY, int endX, int endY) {
        g.setColor(color);
        g.setStroke(new BasicStroke(strokeWidth, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        double ctrlX = WIDTH * 0.35 + random.nextInt((int) (WIDTH * 0.3));
        double ctrlY = 12 + random.nextInt(HEIGHT - 24);
        double y1 = startY + (random.nextInt(14) - 7);
        double y2 = endY + (random.nextInt(14) - 7);
        g.draw(new QuadCurve2D.Double(startX, y1, ctrlX, ctrlY, endX, y2));
    }

    private void drawSubtleDots(Graphics2D g) {
        g.setColor(DOT_COLOR);
        for (int i = 0; i < 24; i++) {
            int x = 8 + random.nextInt(WIDTH - 16);
            int y = 8 + random.nextInt(HEIGHT - 16);
            int r = 2 + random.nextInt(3);
            g.fillOval(x, y, r, r);
        }
    }

    private String toPngDataUri(BufferedImage image) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", baos)) {
                throw new IOException("PNG encoder unavailable");
            }
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(baos.toByteArray());
        } catch (IOException e) {
            throw new BaseException(ErrorCode.SYSTEM_ERROR, "验证码生成失败");
        }
    }
}
