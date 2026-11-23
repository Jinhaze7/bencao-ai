package top.jinhaze.agent.auth.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.user.service.UserService;

@Service
@Slf4j
public class EmailVerificationService {
    private static final SecureRandom RANDOM = new SecureRandom();
    // 验证与消费原子执行；最多尝试5次，成功后立即删除，禁止重放。
    private static final DefaultRedisScript<Long> VERIFY = new DefaultRedisScript<>("""
            local expected = redis.call('HGET', KEYS[1], 'digest')
            if not expected then return 0 end
            if expected == ARGV[1] then
                redis.call('DEL', KEYS[1])
                return 1
            end
            local attempts = redis.call('HINCRBY', KEYS[1], 'attempts', 1)
            if attempts >= 5 then redis.call('DEL', KEYS[1]) end
            return 0
            """, Long.class);
    private static final DefaultRedisScript<Long> SAVE = new DefaultRedisScript<>("""
            redis.call('HSET', KEYS[1], 'digest', ARGV[1], 'attempts', 0)
            redis.call('EXPIRE', KEYS[1], 300)
            return 1
            """, Long.class);
    private final StringRedisTemplate redis;
    private final JavaMailSender mail;
    private final String sender;
    private final String senderName;

    public EmailVerificationService(StringRedisTemplate redis, JavaMailSender mail,
            @Value("${app.mail-from:}") String sender,
            @Value("${app.mail-from-name:}") String senderName) {
        this.redis = redis;
        this.mail = mail;
        this.sender = sender;
        this.senderName = senderName;
    }

    public void send(String rawEmail) {
        if (sender.isBlank()) {
            throw ApiException.of(log, HttpStatus.SERVICE_UNAVAILABLE, "注册邮件尚未配置，请联系系统管理员");
        }
        String email = UserService.normalizeEmail(rawEmail);
        String key = codeKey(email);
        String cooldown = "herbal:register:cooldown:" + email;
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(cooldown, "1", Duration.ofSeconds(60)))) {
            throw ApiException.of(log, HttpStatus.TOO_MANY_REQUESTS, "验证码发送过于频繁，请60秒后重试");
        }
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        redis.execute(SAVE, List.of(key), digest(email, code));
        MimeMessage message = mail.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(senderName.isBlank()
                    ? new InternetAddress(sender)
                    : new InternetAddress(sender, senderName, StandardCharsets.UTF_8.name()));
            helper.setTo(email);
            helper.setSubject("本草AI 注册验证码");
            helper.setText("你的注册验证码是：" + code + "\n验证码5分钟内有效，请勿向他人泄露。\n如非本人操作，请忽略此邮件。",
                    buildHtml(code));
            mail.send(message);
        } catch (MailException | MessagingException | UnsupportedEncodingException exception) {
            redis.delete(List.of(key, cooldown));
            throw ApiException.of(log, HttpStatus.SERVICE_UNAVAILABLE, "验证码邮件发送失败，请稍后重试", exception);
        }
    }

    public void verifyAndConsume(String rawEmail, String code) {
        String email = UserService.normalizeEmail(rawEmail);
        Long result = redis.execute(VERIFY, List.of(codeKey(email)), digest(email, code));
        if (!Long.valueOf(1).equals(result)) {
            throw ApiException.of(log, HttpStatus.BAD_REQUEST, "验证码不正确、已失效或尝试次数过多");
        }
    }

    private static String buildHtml(String code) {
        return """
                <!DOCTYPE html>
                <html lang="zh-CN">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>本草AI 注册验证码</title>
                </head>
                <body style="margin:0;padding:0;background-color:#f4f7f4;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI','PingFang SC','Hiragino Sans GB','Microsoft YaHei',sans-serif;">
                  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background-color:#f4f7f4;padding:32px 0;">
                    <tr>
                      <td align="center">
                        <table role="presentation" width="480" cellpadding="0" cellspacing="0" style="width:480px;max-width:92%;background-color:#ffffff;border-radius:16px;overflow:hidden;box-shadow:0 6px 24px rgba(31,77,52,0.08);">
                          <tr>
                            <td style="background:linear-gradient(135deg,#1f7a4d,#2fa86a);padding:28px 32px;color:#ffffff;">
                              <div style="font-size:20px;font-weight:700;letter-spacing:1px;">本草AI</div>
                              <div style="margin-top:6px;font-size:13px;opacity:0.85;">中药材智能问答与知识库</div>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:32px;">
                              <p style="margin:0 0 8px;font-size:16px;color:#1f3d2e;font-weight:600;">你好，</p>
                              <p style="margin:0 0 24px;font-size:14px;line-height:1.7;color:#5b6b62;">你正在注册本草AI账号，请使用以下验证码完成验证：</p>
                              <div style="text-align:center;margin:0 0 24px;">
                                <span style="display:inline-block;padding:16px 28px;background-color:#eef7f1;border:1px dashed #2fa86a;border-radius:12px;font-size:32px;font-weight:700;letter-spacing:8px;color:#1f7a4d;">{{code}}</span>
                              </div>
                              <p style="margin:0 0 8px;font-size:13px;line-height:1.7;color:#8a978f;">验证码 5 分钟内有效，请勿向他人泄露。</p>
                              <p style="margin:0;font-size:13px;line-height:1.7;color:#8a978f;">如非本人操作，请忽略此邮件。</p>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:18px 32px;background-color:#f7faf8;border-top:1px solid #e8f0eb;text-align:center;font-size:12px;color:#a3b0a8;">
                              本邮件由系统自动发送，请勿直接回复
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.replace("{{code}}", code);
    }

    private static String codeKey(String email) {
        return "herbal:register:code:" + email;
    }

    private static String digest(String email, String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest((email + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
