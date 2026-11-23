package top.jinhaze.agent.config.interceptor;

import lombok.extern.slf4j.Slf4j;
import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import top.jinhaze.agent.auth.service.LoginSessionService;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.user.mapper.UserMapper;

@Component
@Slf4j
public class LoginInterceptor extends SaInterceptor {

    public LoginInterceptor(UserMapper users, LoginSessionService sessions) {
        super(handler -> {
            SaRouter.match("/api/**")
                    // logout 只需注销会话，无需查库/续期，交由控制器幂等处理。
                    .notMatch("/api/auth/login", "/api/auth/register", "/api/auth/email-code", "/api/auth/logout")
                    .check(route -> {
                        StpUtil.checkLogin();
                        if (sessions.requestUser() != null) return;
                        var account = users.findById(StpUtil.getLoginIdAsLong());
                        var cached = sessions.currentUser();
                        if (account.isEmpty() || account.get().status() != 0 || cached == null
                                || account.get().role() != cached.role()) {
                            StpUtil.logout(StpUtil.getLoginId());
                            throw ApiException.of(log, HttpStatus.UNAUTHORIZED, "账号状态或权限已变更，请重新登录");
                        }
                        sessions.bindRequestUser(account.get().sessionUser());
                        // 同时延长Token映射、登录Session和Token Session，按活动续期30分钟。
                        StpUtil.renewTimeout(SaManager.getConfig().getTimeout());
                    });
        });
        // 用户加载完成后，再由后一个拦截器执行注解权限校验。
        isAnnotation(false);
    }
}
