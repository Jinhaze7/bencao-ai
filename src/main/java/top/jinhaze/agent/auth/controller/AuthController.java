package top.jinhaze.agent.auth.controller;

import lombok.RequiredArgsConstructor;
import cn.dev33.satoken.stp.StpUtil;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import top.jinhaze.agent.auth.service.EmailVerificationService;
import top.jinhaze.agent.auth.service.LoginSessionService;
import top.jinhaze.agent.user.model.SessionUser;
import top.jinhaze.agent.user.service.UserService;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {
    private final UserService users;
    private final EmailVerificationService verification;
    private final LoginSessionService sessions;

    /**
     * 获取当前已登录用户的信息。
     */
    @GetMapping("/me")
    public SessionUser me() {
        return sessions.requestUser();
    }

    /**
     * 更新当前登录用户的名字与头像；头像地址由通用图片上传接口返回，确认保存时才写入账号。
     */
    @PutMapping("/me")
    public SessionUser updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        SessionUser user = users.updateProfile(StpUtil.getLoginIdAsLong(), request.username(), request.avatarUrl());
        sessions.updateCurrentUser(user);
        return user;
    }

    /**
     * 向指定邮箱发送注册验证码。
     */
    @PostMapping("/email-code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void emailCode(@Valid @RequestBody EmailRequest request) {
        verification.send(request.email());
    }

    /**
     * 校验邮箱验证码并注册普通用户，返回新用户信息。
     */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public SessionUser register(@Valid @RequestBody RegisterRequest request) {
        UserService.validatePassword(request.password());
        users.assertEmailAvailable(request.email());
        verification.verifyAndConsume(request.email(), request.code());
        return users.createRegularUser(request.username(), request.email(), request.password());
    }

    /**
     * 校验邮箱和密码，建立登录会话并返回用户信息。
     */
    @PostMapping("/login")
    public SessionUser login(@Valid @RequestBody LoginRequest request) {
        SessionUser user = users.authenticate(request.email(), request.password());
        sessions.login(user);
        return user;
    }

    /**
     * 退出当前账号并注销登录会话。
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
        StpUtil.logout();
    }

    public record EmailRequest(@NotBlank @Email @Size(max = 254) String email) {}
    public record UpdateProfileRequest(
            @NotBlank @Size(max = 64) String username,
            @Size(max = 2048) String avatarUrl) {}
    public record LoginRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 72) String password) {}
    public record RegisterRequest(
            @NotBlank @Size(max = 64) String username,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Pattern(regexp = "[0-9]{6}", message = "验证码必须为6位数字") String code) {}
}
