package top.jinhaze.agent.user.model;

public record UserAccount(long id, String username, String email, String passwordHash, int role, int status, String avatarUrl) {
    public SessionUser sessionUser() {
        return new SessionUser(id, username, email, role, avatarUrl);
    }
}
