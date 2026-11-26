package top.jinhaze.agent.user.service;

import lombok.extern.slf4j.Slf4j;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import cn.dev33.satoken.secure.BCrypt;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.stereotype.Service;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.user.mapper.UserMapper;
import top.jinhaze.agent.user.model.SessionUser;
import top.jinhaze.agent.user.model.UserAccount;

@Service
@Slf4j
public class UserService {
    private final UserMapper users;
    private final String dummyHash;

    public UserService(UserMapper users) {
        this.users = users;
        this.dummyHash = BCrypt.hashpw("invalid-login-placeholder");
    }

    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public SessionUser currentUser() {
        long id = StpUtil.getLoginIdAsLong();
        return users.findById(id)
                .filter(account -> account.status() == 0)
                .map(UserAccount::sessionUser)
                .orElseThrow(() -> ApiException.of(log, HttpStatus.UNAUTHORIZED, "登录状态已失效，请重新登录"));
    }

    /** 供 Sa-Token 角色注解使用；账号不存在或已禁用时返回空角色。 */
    public List<String> roleList(Object loginId) {
        long id;
        try {
            id = Long.parseLong(loginId.toString());
        } catch (NumberFormatException exception) {
            return List.of();
        }
        UserAccount account = users.findById(id).orElse(null);
        return account == null || account.status() != 0
                ? List.of()
                : List.of(Integer.toString(account.role()));
    }

    public SessionUser authenticate(String email, String password) {
        UserAccount user = users.findByEmail(normalizeEmail(email)).orElse(null);
        boolean matches = password.getBytes(StandardCharsets.UTF_8).length <= 72
                && BCrypt.checkpw(password, user == null ? dummyHash : user.passwordHash());
        if (user == null || !matches || user.status() != 0) {
            throw ApiException.of(log, HttpStatus.UNAUTHORIZED, "邮箱或密码不正确，或账号已被禁用");
        }
        return user.sessionUser();
    }

    public void assertEmailAvailable(String email) {
        if (users.findByEmail(normalizeEmail(email)).isPresent()) {
            throw ApiException.of(log, HttpStatus.CONFLICT, "该邮箱已被使用");
        }
    }

    public SessionUser createRegularUser(String username, String email, String password) {
        return create(username, email, password, 0);
    }

    public SessionUser createAdministrator(String username, String email, String password) {
        return create(username, email, password, 2);
    }

    public SessionUser updateProfile(long userId, String username, String avatarUrl) {
        String avatar = normalizeAvatarUrl(avatarUrl);
        UserAccount current = users.findById(userId)
                .orElseThrow(() -> ApiException.of(log, HttpStatus.UNAUTHORIZED, "账号不存在或已被禁用，请重新登录"));
        // 名字和头像合并为一条 UPDATE，避免两次往返；avatar 为 null 时保留原头像。
        if (!users.updateProfile(userId, username.strip(), avatar)) {
            throw ApiException.of(log, HttpStatus.UNAUTHORIZED, "账号不存在或已被禁用，请重新登录");
        }
        return new SessionUser(userId, username.strip(), current.email(), current.role(),
                avatar != null ? avatar : current.avatarUrl());
    }

    /**
     * 头像地址来自通用图片上传接口，只接受合法的绝对 http(s) 链接；null 表示不修改头像。
     */
    private String normalizeAvatarUrl(String avatarUrl) {
        if (avatarUrl == null) return null;
        String trimmed = avatarUrl.strip();
        if (trimmed.isEmpty()) return null;
        try {
            URI uri = URI.create(trimmed);
            if (uri.getHost() == null || uri.getUserInfo() != null
                    || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException exception) {
            throw ApiException.of(log, HttpStatus.BAD_REQUEST, "头像地址无效，请重新上传");
        }
        return trimmed;
    }

    private SessionUser create(String username, String email, String password, int role) {
        validatePassword(password);
        try {
            return users.create(username.strip(), normalizeEmail(email), BCrypt.hashpw(password), role)
                    .sessionUser();
        } catch (DuplicateKeyException exception) {
            throw ApiException.of(log, HttpStatus.CONFLICT, "该邮箱已被使用");
        }
    }

    public static void validatePassword(String password) {
        if (password == null || password.length() < 8 || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.of(log, HttpStatus.BAD_REQUEST, "密码至少8个字符，UTF-8编码后最多72字节");
        }
    }

    /**
     * 管理员查看全部用户，不返回密码哈希。
     */
    public List<UserSummary> listUsers() {
        return users.listAll().stream()
                .map(account -> new UserSummary(account.id(), account.username(), account.email(),
                        account.role(), account.status(), account.avatarUrl()))
                .toList();
    }

    /**
     * 管理员重置指定用户的登录密码，覆盖为新密码。
     * 普通管理员不能重置超级管理员的密码，避免提权。
     */
    public void resetPassword(long actorId, long userId, String password) {
        validatePassword(password);
        UserAccount target = users.findById(userId)
                .orElseThrow(() -> ApiException.of(log, HttpStatus.NOT_FOUND, "用户不存在"));
        UserAccount actor = users.findById(actorId)
                .orElseThrow(() -> ApiException.of(log, HttpStatus.UNAUTHORIZED, "登录状态已失效，请重新登录"));
        if (actor.role() != 1 && target.role() == 1) {
            throw ApiException.of(log, HttpStatus.FORBIDDEN, "普通管理员不能重置超级管理员的密码");
        }
        if (!users.updatePassword(userId, BCrypt.hashpw(password))) {
            throw ApiException.of(log, HttpStatus.NOT_FOUND, "用户不存在");
        }
        // 密码变更后强制该用户重新登录。
        StpUtil.kickout(userId);
    }

    public record UserSummary(long id, String username, String email, int role, int status, String avatarUrl) {}
}
