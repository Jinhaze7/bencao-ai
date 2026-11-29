package top.jinhaze.agent.user.dto;

public record UserSummary(long id, String username, String email, int role, int status, String avatarUrl) {}
