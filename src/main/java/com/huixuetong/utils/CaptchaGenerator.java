package com.huixuetong.utils;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 图形验证码生成器（JDK 自带 Java2D，不引第三方依赖）
 * <p>
 * 4 位字符，去掉 0/O/1/I 等易混字符；输出 PNG 的 Base64（不含 data URI 前缀）。
 */
public final class CaptchaGenerator {

    /** 易混字符已剔除：0 O 1 I */
    private static final char[] ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray();
    private static final int WIDTH = 120;
    private static final int HEIGHT = 40;
    private static final int CODE_LENGTH = 4;
    private static final SecureRandom RANDOM = new SecureRandom();

    private CaptchaGenerator() {
    }

    /** 生成 4 位随机验证码文本 */
    public static String randomCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        }
        return sb.toString();
    }

    /** 把验证码渲染成 PNG 并返回 Base64 字符串 */
    public static String toBase64Png(String code) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(248, 249, 250));
            g.fillRect(0, 0, WIDTH, HEIGHT);

            // 干扰线
            g.setStroke(new BasicStroke(1.2f));
            for (int i = 0; i < 6; i++) {
                g.setColor(randomColor(160, 220));
                g.drawLine(RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT),
                        RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT));
            }

            // 噪点
            for (int i = 0; i < 40; i++) {
                g.setColor(randomColor(150, 210));
                g.fillOval(RANDOM.nextInt(WIDTH), RANDOM.nextInt(HEIGHT), 2, 2);
            }

            // 字符：逐字随机颜色 + 轻微旋转
            int step = (WIDTH - 20) / CODE_LENGTH;
            for (int i = 0; i < code.length(); i++) {
                Graphics2D gc = (Graphics2D) g.create();
                try {
                    gc.setFont(new Font("SansSerif", Font.BOLD, 26 + RANDOM.nextInt(4)));
                    gc.setColor(randomColor(20, 120));
                    double angle = (RANDOM.nextDouble() - 0.5) * 0.5;
                    int x = 12 + i * step;
                    int y = 30 + RANDOM.nextInt(6) - 3;
                    gc.rotate(angle, x, y);
                    gc.drawString(String.valueOf(code.charAt(i)), x, y);
                } finally {
                    gc.dispose();
                }
            }
        } finally {
            g.dispose();
        }

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException("验证码渲染失败", e);
        }
    }

    private static Color randomColor(int min, int max) {
        int range = max - min;
        return new Color(min + RANDOM.nextInt(range), min + RANDOM.nextInt(range), min + RANDOM.nextInt(range));
    }
}
