package top.jinhaze.agent.config;

import cn.dev33.satoken.stp.StpInterface;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import top.jinhaze.agent.config.interceptor.LoginInterceptor;
import top.jinhaze.agent.auth.service.LoginSessionService;
import cn.dev33.satoken.interceptor.SaInterceptor;

@Configuration
public class SaTokenConfiguration implements WebMvcConfigurer {
    private final LoginSessionService sessions;
    private final LoginInterceptor loginInterceptor;

    public SaTokenConfiguration(LoginSessionService sessions, LoginInterceptor loginInterceptor) {
        this.sessions = sessions;
        this.loginInterceptor = loginInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(loginInterceptor).addPathPatterns("/api/**");
        registry.addInterceptor(new SaInterceptor()).addPathPatterns("/api/**");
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
                var user = sessions.requestUser();
                return user != null && Long.toString(user.id()).equals(loginId.toString())
                        ? List.of(Integer.toString(user.role())) : List.of();
            }
        };
    }
}
