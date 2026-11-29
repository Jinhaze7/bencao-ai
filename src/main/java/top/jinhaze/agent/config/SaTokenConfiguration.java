package top.jinhaze.agent.config;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.router.SaRouter;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import top.jinhaze.agent.user.service.UserService;

@Configuration
public class SaTokenConfiguration implements WebMvcConfigurer {
    private final UserService users;

    public SaTokenConfiguration(UserService users) {
        this.users = users;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handler -> SaRouter.match("/api/**")
                // logout 只需注销会话，无需校验身份，交由控制器幂等处理。
                .notMatch("/api/auth/login", "/api/auth/register", "/api/auth/email-code", "/api/auth/logout", "/api/auth/password/reset")
                .check(route -> StpUtil.checkLogin())))
                .addPathPatterns("/api/**");
    }

    @Bean
    StpInterface stpInterface() {
        return new StpInterface() {
            @Override
            public List<String> getPermissionList(Object loginId, String loginType) {
                return List.of();
            }

            @Override
            public List<String> getRoleList(Object loginId, String loginType) {
                return users.roleList(loginId);
            }
        };
    }
}
