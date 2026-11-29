package top.jinhaze.agent.user.model;

/**
 * 用户角色，编码与数据库 user.role 列保持一致：0 普通用户、1 超级管理员、2 普通管理员。
 * {@link #SA_ROLE_*} 为 Sa-Token 角色标识的编译期常量，供 @SaCheckRole 注解直接引用。
 */
public enum UserRole {
    REGULAR(0, "0"),
    SUPER_ADMIN(1, "1"),
    ADMIN(2, "2");

    public static final String SA_ROLE_REGULAR = "0";
    public static final String SA_ROLE_SUPER_ADMIN = "1";
    public static final String SA_ROLE_ADMIN = "2";

    private final int code;
    private final String saRole;

    UserRole(int code, String saRole) {
        this.code = code;
        this.saRole = saRole;
    }

    public int code() {
        return code;
    }

    public String saRole() {
        return saRole;
    }

    /** 数据库角色编码转枚举；数据库 CHECK 约束保证 code 只能是 0/1/2。 */
    public static UserRole fromCode(int code) {
        return switch (code) {
            case 0 -> REGULAR;
            case 1 -> SUPER_ADMIN;
            case 2 -> ADMIN;
            default -> throw new IllegalArgumentException("未知用户角色编码: " + code);
        };
    }
}
