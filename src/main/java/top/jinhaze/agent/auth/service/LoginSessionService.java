package top.jinhaze.agent.auth.service;

import cn.dev33.satoken.stp.SaLoginModel;
import cn.dev33.satoken.stp.StpUtil;
import cn.dev33.satoken.context.SaHolder;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.HashMap;
import org.springframework.stereotype.Service;
import top.jinhaze.agent.user.model.SessionUser;

@Service
public class LoginSessionService {
    private static final String REQUEST_USER = LoginSessionService.class.getName() + ".user";
    private static final String CURRENT_USER = "currentUser";
    private final ObjectMapper json;

    public LoginSessionService(ObjectMapper json) {
        this.json = json;
    }

    public void login(SessionUser user) {
        if (StpUtil.isLogin()) {
            StpUtil.logout(); // 同一浏览器重新登录时废弃旧凭证，不复用Session ID。
        }
        StpUtil.login(user.id(), new SaLoginModel().setIsLastingCookie(false));
        updateCurrentUser(user);
    }

    public void updateCurrentUser(SessionUser user) {
        StpUtil.checkLogin();
        Map<String, Object> identity = new HashMap<>(Map.of(
                "id", user.id(), "username", user.username(), "email", user.email(), "role", user.role()));
        identity.put("avatarUrl", user.avatarUrl());
        StpUtil.getTokenSession().set(CURRENT_USER, identity);
        bindRequestUser(user);
    }

    public void bindRequestUser(SessionUser user) {
        SaHolder.getStorage().set(REQUEST_USER, user);
    }

    /** 仅读取本次请求已校验的用户，不回退查库或跨请求缓存。 */
    public SessionUser requestUser() {
        return (SessionUser) SaHolder.getStorage().get(REQUEST_USER);
    }

    /**
     * 读取登录时写入 TokenSession 的身份快照（Redis，不查库）。
     * 快照是每请求鉴权的权威来源；缺失或格式异常时返回 null，由拦截器强制重新登录。
     */
    public SessionUser currentUser() {
        Object raw = StpUtil.getTokenSession().get(CURRENT_USER);
        if (raw == null) return null;
        try {
            return json.convertValue(raw, SessionUser.class);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    /**
     * 让指定用户的全部会话立即失效。
     * 账号的角色、状态或密码一旦变更，必须调用此方法，否则旧 TokenSession 中的快照仍是旧权限。
     */
    public void invalidate(long userId) {
        StpUtil.kickout(userId);
    }
}
