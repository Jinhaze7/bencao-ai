package top.jinhaze.agent.auth.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.UncheckedIOException;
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
import org.springframework.core.io.ClassPathResource;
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
    private final String htmlTemplate;

    public EmailVerificationService(StringRedisTemplate redis, JavaMailSender mail,
            @Value("${app.mail-from:}") String sender,
            @Value("${app.mail-from-name:}") String senderName) {
        this.redis = redis;
        this.mail = mail;
        this.sender = sender;
        this.senderName = senderName;
        this.htmlTemplate = loadHtmlTemplate();
    }

    public void send(String rawEmail, VerificationPurpose purpose) {
        if (sender.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "邮件服务尚未配置，请联系系统管理员");
        }
        String email = UserService.normalizeEmail(rawEmail);
        String key = codeKey(email, purpose);
        String cooldown = cooldownKey(email, purpose);
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(cooldown, "1", Duration.ofSeconds(60)))) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "验证码发送过于频繁，请60秒后重试");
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
            helper.setSubject(purpose.subject());
            helper.setText(buildText(code, purpose), buildHtml(code, purpose));
            mail.send(message);
        } catch (MailException | MessagingException | UnsupportedEncodingException exception) {
            redis.delete(List.of(key, cooldown));
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "验证码邮件发送失败，请稍后重试", exception);
        }
    }

    public void verifyAndConsume(String rawEmail, String code, VerificationPurpose purpose) {
        String email = UserService.normalizeEmail(rawEmail);
        Long result = redis.execute(VERIFY, List.of(codeKey(email, purpose)), digest(email, code));
        if (!Long.valueOf(1).equals(result)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "验证码不正确、已失效或尝试次数过多");
        }
    }

    private static String buildText(String code, VerificationPurpose purpose) {
        return purpose.intro() + "，" + purpose.action() + "\n验证码：" + code
                + "\n验证码5分钟内有效，请勿向他人泄露。\n如非本人操作，请忽略此邮件。";
    }

    private String buildHtml(String code, VerificationPurpose purpose) {
        return htmlTemplate
                .replace("{{subject}}", purpose.subject())
                .replace("{{intro}}", purpose.intro())
                .replace("{{action}}", purpose.action())
                .replace("{{code}}", code);
    }

    private static String loadHtmlTemplate() {
        try {
            return new ClassPathResource("templates/email-verification.html")
                    .getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException("读取邮件模板失败", exception);
        }
    }

    private static String codeKey(String email, VerificationPurpose purpose) {
        return purpose.keyPrefix() + ":code:" + email;
    }

    private static String cooldownKey(String email, VerificationPurpose purpose) {
        return purpose.keyPrefix() + ":cooldown:" + email;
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
