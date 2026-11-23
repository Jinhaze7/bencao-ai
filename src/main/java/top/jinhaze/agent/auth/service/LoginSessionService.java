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
        StpUtil.getTokenSession().set("currentUser", identity);
        bindRequestUser(user);
    }

    public void bindRequestUser(SessionUser user) {
        SaHolder.getStorage().set(REQUEST_USER, user);
    }

    /** 仅读取本次请求已校验的用户，不回退查库或跨请求缓存。 */
    public SessionUser requestUser() {
        return (SessionUser) SaHolder.getStorage().get(REQUEST_USER);
    }

    public SessionUser currentUser() {
        StpUtil.checkLogin();
        return json.convertValue(StpUtil.getTokenSession().get("currentUser"), SessionUser.class);
    }
}
