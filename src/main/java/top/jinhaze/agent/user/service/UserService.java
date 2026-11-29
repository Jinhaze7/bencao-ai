package top.jinhaze.agent.user.service;

import cn.dev33.satoken.secure.BCrypt;
import cn.dev33.satoken.stp.StpUtil;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.user.dto.UserSummary;
import top.jinhaze.agent.user.mapper.UserMapper;
import top.jinhaze.agent.user.model.SessionUser;
import top.jinhaze.agent.user.model.UserAccount;
import top.jinhaze.agent.user.model.UserRole;
import top.jinhaze.agent.user.model.UserStatus;

@Service
@Slf4j
public class UserService {
    public static final int MIN_PASSWORD_CHARS = 8;
    public static final int MAX_PASSWORD_BYTES = 72;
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
                .filter(account -> account.status() == UserStatus.ACTIVE.code())
                .map(UserAccount::sessionUser)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "登录状态已失效，请重新登录"));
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
        return account == null || account.status() != UserStatus.ACTIVE.code()
                ? List.of()
                : List.of(UserRole.fromCode(account.role()).saRole());
    }

    public SessionUser authenticate(String email, String password) {
        UserAccount user = users.findByEmail(normalizeEmail(email)).orElse(null);
        boolean matches = password.getBytes(StandardCharsets.UTF_8).length <= MAX_PASSWORD_BYTES
                && BCrypt.checkpw(password, user == null ? dummyHash : user.passwordHash());
        if (user == null || !matches || user.status() != UserStatus.ACTIVE.code()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "邮箱或密码不正确，或账号已被禁用");
        }
        return user.sessionUser();
    }

    public void assertEmailAvailable(String email) {
        if (users.findByEmail(normalizeEmail(email)).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "该邮箱已被使用");
        }
    }

    /**
     * 找回密码前校验邮箱：账号必须存在且未被禁用。
     */
    public UserAccount requireActiveByEmail(String email) {
        UserAccount account = users.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "该邮箱尚未注册"));
        if (account.status() != UserStatus.ACTIVE.code()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "该账号已被禁用，无法找回密码");
        }
        return account;
    }

    public SessionUser createRegularUser(String username, String email, String password) {
        return create(username, email, password, UserRole.REGULAR.code());
    }

    public SessionUser createAdministrator(String username, String email, String password) {
        return create(username, email, password, UserRole.ADMIN.code());
    }

    public SessionUser updateProfile(long userId, String username, String avatarUrl) {
        String avatar = normalizeAvatarUrl(avatarUrl);
        UserAccount current = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "账号不存在或已被禁用，请重新登录"));
        // 名字和头像合并为一条 UPDATE，避免两次往返；avatar 为 null 时保留原头像。
        if (!users.updateProfile(userId, username.strip(), avatar)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "账号不存在或已被禁用，请重新登录");
        }
        return new SessionUser(userId, username.strip(), current.email(), current.role(),
                avatar != null ? avatar : current.avatarUrl());
    }

    /**
     * 修改/重置密码：校验强度后覆盖为新的 BCrypt 哈希。
     * 密码变更后强制该用户的所有会话重新登录，避免旧会话继续有效。
     */
    public void changePassword(long userId, String password) {
        validatePassword(password);
        if (!users.updatePassword(userId, BCrypt.hashpw(password))) {
            throw new ApiException(HttpStatus.NOT_FOUND, "用户不存在");
        }
        StpUtil.kickout(userId);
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
            throw new ApiException(HttpStatus.BAD_REQUEST, "头像地址无效，请重新上传");
        }
        return trimmed;
    }

    private SessionUser create(String username, String email, String password, int role) {
        validatePassword(password);
        try {
            return users.create(username.strip(), normalizeEmail(email), BCrypt.hashpw(password), role)
                    .sessionUser();
        } catch (DuplicateKeyException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "该邮箱已被使用");
        }
    }

    /** 密码策略唯一权威：非空白、至少 8 个字符、UTF-8 编码后最多 72 字节（BCrypt 安全上限）。 */
    public static void validatePassword(String password) {
        if (password == null || password.isBlank()
                || password.length() < MIN_PASSWORD_CHARS
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "密码至少" + MIN_PASSWORD_CHARS + "个字符，UTF-8 编码后最多" + MAX_PASSWORD_BYTES + "字节");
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
        UserAccount target = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "用户不存在"));
        UserAccount actor = users.findById(actorId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "登录状态已失效，请重新登录"));
        if (actor.role() != UserRole.SUPER_ADMIN.code() && target.role() == UserRole.SUPER_ADMIN.code()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "普通管理员不能重置超级管理员的密码");
        }
        changePassword(userId, password);
    }

}
