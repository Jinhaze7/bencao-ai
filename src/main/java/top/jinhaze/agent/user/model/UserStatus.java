package top.jinhaze.agent.user.model;

/**
 * 用户账号状态，编码与数据库 user.status 列保持一致：0 正常、1 禁用。
 */
public enum UserStatus {
    ACTIVE(0),
    DISABLED(1);

    private final int code;

    UserStatus(int code) {
        this.code = code;
    }

    public int code() {
        return code;
    }
}
