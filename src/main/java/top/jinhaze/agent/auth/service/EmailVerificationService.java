package top.jinhaze.agent.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.user.service.UserService;

@Service
public class EmailVerificationService {
    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);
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

    public EmailVerificationService(StringRedisTemplate redis, JavaMailSender mail,
            @Value("${app.mail-from:}") String sender) {
        this.redis = redis;
        this.mail = mail;
        this.sender = sender;
    }

    public void send(String rawEmail) {
        if (sender.isBlank()) {
            log.error("Business exception: status=SERVICE_UNAVAILABLE, message=注册邮件尚未配置，请联系系统管理员");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "注册邮件尚未配置，请联系系统管理员");
        }
        String email = UserService.normalizeEmail(rawEmail);
        String key = codeKey(email);
        String cooldown = "scope:register:cooldown:" + email;
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(cooldown, "1", Duration.ofSeconds(60)))) {
            log.warn("Business exception: status=TOO_MANY_REQUESTS, message=验证码发送过于频繁，请60秒后重试");
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "验证码发送过于频繁，请60秒后重试");
        }
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        redis.execute(SAVE, List.of(key), digest(email, code));
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(email);
        message.setSubject("Scope 注册验证码");
        message.setText("你的注册验证码是：" + code + "\n验证码5分钟内有效，请勿向他人泄露。\n如非本人操作，请忽略此邮件。");
        try {
            mail.send(message);
        } catch (MailException exception) {
            log.error("验证码邮件发送失败，请检查 SMTP 主机、端口、加密方式和授权码配置", exception);
            redis.delete(List.of(key, cooldown));
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "验证码邮件发送失败，请稍后重试");
        }
    }

    public void verifyAndConsume(String rawEmail, String code) {
        String email = UserService.normalizeEmail(rawEmail);
        Long result = redis.execute(VERIFY, List.of(codeKey(email)), digest(email, code));
        if (!Long.valueOf(1).equals(result)) {
            log.warn("Business exception: status=BAD_REQUEST, message=验证码不正确、已失效或尝试次数过多");
            throw new ApiException(HttpStatus.BAD_REQUEST, "验证码不正确、已失效或尝试次数过多");
        }
    }

    private static String codeKey(String email) {
        return "scope:register:code:" + email;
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
