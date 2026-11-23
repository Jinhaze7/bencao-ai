package top.jinhaze.agent.config;

import lombok.extern.slf4j.Slf4j;
import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import top.jinhaze.agent.auth.service.LoginSessionService;
import top.jinhaze.agent.common.ApiException;

@Component
@Slf4j
public class LoginInterceptor extends SaInterceptor {

    public LoginInterceptor(LoginSessionService sessions) {
        super(handler -> {
            SaRouter.match("/api/**")
                    // logout 只需注销会话，无需校验身份/续期，交由控制器幂等处理。
                    .notMatch("/api/auth/login", "/api/auth/register", "/api/auth/email-code", "/api/auth/logout")
                    .check(route -> {
                        StpUtil.checkLogin();
                        if (sessions.requestUser() != null) return;
                        // 身份快照在登录时写入 TokenSession（Redis），本请求只读快照，不回查 MySQL。
                        // 账号状态/角色/密码变更由写操作主动调用 sessions.invalidate 使旧会话失效。
                        var current = sessions.currentUser();
                        if (current == null) {
                            StpUtil.logout(StpUtil.getLoginId());
                            throw ApiException.of(log, HttpStatus.UNAUTHORIZED, "登录状态已失效，请重新登录");
                        }
                        sessions.bindRequestUser(current);
                        // 同时延长Token映射、登录Session和Token Session，按活动续期30分钟。
                        StpUtil.renewTimeout(SaManager.getConfig().getTimeout());
                    });
        });
        // 用户加载完成后，再由后一个拦截器执行注解权限校验。
        isAnnotation(false);
    }
}
