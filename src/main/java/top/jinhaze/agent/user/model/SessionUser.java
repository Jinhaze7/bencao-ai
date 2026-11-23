package top.jinhaze.agent.user.model;

import java.io.Serializable;

// Redis中的登录身份只包含展示和鉴权信息，不包含密码哈希。
public record SessionUser(long id, String username, String email, int role, String avatarUrl) implements Serializable {}
