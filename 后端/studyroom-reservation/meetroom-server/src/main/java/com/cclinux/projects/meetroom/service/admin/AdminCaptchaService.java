package com.cclinux.projects.meetroom.service.admin;

import com.cclinux.framework.exception.AppException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import java.util.List;

@Service
public class AdminCaptchaService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String DIGITS = "23456789";
    private static final String UPPERCASE = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWERCASE = "abcdefghjkmnpqrstuvwxyz";
    private static final String ALPHABET = DIGITS + UPPERCASE + LOWERCASE;
    private final JdbcTemplate db;
    public AdminCaptchaService(JdbcTemplate db) { this.db = db; }

    public Map<String, Object> create() {
        String id = UUID.randomUUID().toString().replace("-", "");
        String answer = generateAnswer();
        String image = render(answer);
        long now = System.currentTimeMillis();
        // Delete concrete primary keys instead of locking an expiry-index range.
        // Concurrent inserts/consumers must not contend on empty index gaps.
        List<String> expired = db.queryForList("SELECT id FROM meetroom_admin_captcha WHERE expires_at < ? LIMIT 100", String.class, now);
        for (String expiredId : expired) db.update("DELETE FROM meetroom_admin_captcha WHERE id=?", expiredId);
        db.update("INSERT INTO meetroom_admin_captcha(id,answer_hash,expires_at) VALUES(?,?,?)", id, hash(id, answer), now + 120000);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("captchaId", id); result.put("image", image); result.put("expiresIn", 120);
        return result;
    }

    static String generateAnswer() {
        char[] chars = new char[5];
        chars[0] = UPPERCASE.charAt(RANDOM.nextInt(UPPERCASE.length()));
        chars[1] = LOWERCASE.charAt(RANDOM.nextInt(LOWERCASE.length()));
        chars[2] = DIGITS.charAt(RANDOM.nextInt(DIGITS.length()));
        for (int i = 3; i < chars.length; i++) chars[i] = ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length()));
        // Shuffle the required character groups so their positions are not fixed.
        for (int i = chars.length - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            char temp = chars[i]; chars[i] = chars[j]; chars[j] = temp;
        }
        return new String(chars);
    }

    // Return a boolean so incorrect answers still commit the one-time consumption.
    @Transactional
    public boolean consume(String id, String answer) {
        if (id == null || !id.matches("[a-f0-9]{32}") || answer == null) return false;
        List<Map<String, Object>> rows = db.queryForList("SELECT answer_hash,expires_at FROM meetroom_admin_captcha WHERE id=? FOR UPDATE", id);
        if (rows.isEmpty()) return false;
        db.update("DELETE FROM meetroom_admin_captcha WHERE id=?", id);
        Map<String, Object> row = rows.get(0);
        return ((Number) row.get("expires_at")).longValue() > System.currentTimeMillis()
            && MessageDigest.isEqual(row.get("answer_hash").toString().getBytes(StandardCharsets.US_ASCII), hash(id, answer).getBytes(StandardCharsets.US_ASCII));
    }

    static String hash(String id, String answer) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest((id + ":" + answer.trim().toUpperCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) hex.append(String.format("%02x", b & 255));
            return hex.toString();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private String render(String answer) {
        BufferedImage image = new BufferedImage(160, 52, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(new Color(239, 246, 255)); g.fillRect(0, 0, 160, 52);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            for (int i = 0; i < 7; i++) {
                g.setColor(new Color(140 + RANDOM.nextInt(80), 160 + RANDOM.nextInt(70), 190 + RANDOM.nextInt(60)));
                g.drawLine(RANDOM.nextInt(160), RANDOM.nextInt(52), RANDOM.nextInt(160), RANDOM.nextInt(52));
            }
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 29));
            for (int i = 0; i < answer.length(); i++) {
                g.setColor(new Color(25 + RANDOM.nextInt(65), 50 + RANDOM.nextInt(65), 100 + RANDOM.nextInt(75)));
                double rotation = (RANDOM.nextDouble() - .5) * .35;
                g.rotate(rotation, 19 + i * 29, 27);
                g.drawString(answer.substring(i, i + 1), 8 + i * 29, 35 + RANDOM.nextInt(5));
                g.rotate(-rotation, 19 + i * 29, 27);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream(); ImageIO.write(image, "png", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (Exception e) { throw new AppException("验证码生成失败，请重试"); }
        finally { g.dispose(); }
    }
}
