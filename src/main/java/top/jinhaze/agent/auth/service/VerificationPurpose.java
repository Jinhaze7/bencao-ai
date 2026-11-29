package top.jinhaze.agent.auth.service;

/**
 * 邮箱验证码的业务场景，决定 Redis 存储键前缀与邮件文案。
 * 不同场景的验证码相互隔离，避免注册验证码被用于找回/修改密码。
 */
public enum VerificationPurpose {
    REGISTER("herbal:register", "本草AI 注册验证码", "你正在注册本草AI账号", "请使用以下验证码完成注册验证："),
    RESET_PASSWORD("herbal:reset-password", "本草AI 找回密码验证码", "你正在找回本草AI账号的登录密码", "请使用以下验证码完成身份验证："),
    CHANGE_PASSWORD("herbal:change-password", "本草AI 修改密码验证码", "你正在修改本草AI账号的登录密码", "请使用以下验证码完成身份验证：");

    private final String keyPrefix;
    private final String subject;
    private final String intro;
    private final String action;

    VerificationPurpose(String keyPrefix, String subject, String intro, String action) {
        this.keyPrefix = keyPrefix;
        this.subject = subject;
        this.intro = intro;
        this.action = action;
    }

    public String keyPrefix() {
        return keyPrefix;
    }

    public String subject() {
        return subject;
    }

    public String intro() {
        return intro;
    }

    public String action() {
        return action;
    }
}
