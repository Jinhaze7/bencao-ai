package top.jinhaze.agent.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import cn.dev33.satoken.secure.BCrypt;
import org.springframework.stereotype.Service;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.user.mapper.UserMapper;
import top.jinhaze.agent.user.model.SessionUser;
import top.jinhaze.agent.user.model.UserAccount;
import top.jinhaze.agent.auth.service.LoginSessionService;

@Service
public class UserService {
    private static final Logger log = LoggerFactory.getLogger(UserService.class);
    private final UserMapper users;
    private final LoginSessionService sessions;
    private final String dummyHash;

    public UserService(UserMapper users, LoginSessionService sessions) {
        this.users = users;
        this.sessions = sessions;
        this.dummyHash = BCrypt.hashpw("invalid-login-placeholder");
    }

    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public SessionUser authenticate(String email, String password) {
        UserAccount user = users.findByEmail(normalizeEmail(email)).orElse(null);
        boolean matches = password.getBytes(StandardCharsets.UTF_8).length <= 72
                && BCrypt.checkpw(password, user == null ? dummyHash : user.passwordHash());
        if (user == null || !matches || user.status() != 0) {
            log.warn("Business exception: status=UNAUTHORIZED, message=邮箱或密码不正确，或账号已被禁用");
            throw new ApiException(HttpStatus.UNAUTHORIZED, "邮箱或密码不正确，或账号已被禁用");
        }
        return user.sessionUser();
    }

    public SessionUser createRegularUser(String username, String email, String password) {
        return create(username, email, password, 0);
    }

    public SessionUser createAdministrator(String username, String email, String password) {
        return create(username, email, password, 2);
    }

    public SessionUser updateUsername(long userId, String username) {
        if (username == null || username.isBlank() || username.length() > 64) {
            log.warn("Business exception: status=BAD_REQUEST, message=名字不能为空，且最多64个字符");
            throw new ApiException(HttpStatus.BAD_REQUEST, "名字不能为空，且最多64个字符");
        }
        if (!users.updateUsername(userId, username.strip())) {
            log.warn("Business exception: status=UNAUTHORIZED, message=账号不存在或已被禁用，请重新登录");
            throw new ApiException(HttpStatus.UNAUTHORIZED, "账号不存在或已被禁用，请重新登录");
        }
        SessionUser current = sessions.requestUser();
        return new SessionUser(userId, username.strip(), current.email(), current.role(), current.avatarUrl());
    }

    private SessionUser create(String username, String email, String password, int role) {
        validatePassword(password);
        try {
            return users.create(username.strip(), normalizeEmail(email), BCrypt.hashpw(password), role)
                    .sessionUser();
        } catch (DuplicateKeyException exception) {
            log.warn("Business exception: status=CONFLICT, message=该邮箱已被使用");
            throw new ApiException(HttpStatus.CONFLICT, "该邮箱已被使用");
        }
    }

    public static void validatePassword(String password) {
        if (password == null || password.length() < 8 || password.isBlank()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            log.warn("Business exception: status=BAD_REQUEST, message=密码至少8个字符，UTF-8编码后最多72字节");
            throw new ApiException(HttpStatus.BAD_REQUEST, "密码至少8个字符，UTF-8编码后最多72字节");
        }
    }
}
