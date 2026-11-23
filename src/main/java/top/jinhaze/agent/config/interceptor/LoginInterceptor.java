package top.jinhaze.agent.config.interceptor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
public class LoginInterceptor extends SaInterceptor {
    private static final Logger log = LoggerFactory.getLogger(LoginInterceptor.class);

    public LoginInterceptor(UserMapper users, LoginSessionService sessions) {
        super(handler -> {
            SaRouter.match("/api/**")
                    .notMatch("/api/auth/login", "/api/auth/register", "/api/auth/email-code")
                    .check(route -> {
                        StpUtil.checkLogin();
                        if (sessions.requestUser() != null) return;
                        var account = users.findById(StpUtil.getLoginIdAsLong());
                        var cached = sessions.currentUser();
                        if (account.isEmpty() || account.get().status() != 0 || cached == null
                                || account.get().role() != cached.role()) {
                            StpUtil.logout(StpUtil.getLoginId());
                            log.warn("Business exception: status=UNAUTHORIZED, message=账号状态或权限已变更，请重新登录");
                            throw new ApiException(HttpStatus.UNAUTHORIZED, "账号状态或权限已变更，请重新登录");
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
