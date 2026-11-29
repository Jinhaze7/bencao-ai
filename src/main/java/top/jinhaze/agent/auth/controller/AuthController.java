package top.jinhaze.agent.auth.controller;

import cn.dev33.satoken.stp.SaLoginModel;
import cn.dev33.satoken.stp.StpUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import top.jinhaze.agent.auth.dto.ChangePasswordRequest;
import top.jinhaze.agent.auth.dto.EmailRequest;
import top.jinhaze.agent.auth.dto.LoginRequest;
import top.jinhaze.agent.auth.dto.PasswordResetRequest;
import top.jinhaze.agent.auth.dto.RegisterRequest;
import top.jinhaze.agent.auth.dto.UpdateProfileRequest;
import top.jinhaze.agent.auth.service.EmailVerificationService;
import top.jinhaze.agent.auth.service.VerificationPurpose;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.user.model.SessionUser;
import top.jinhaze.agent.user.model.UserAccount;
import top.jinhaze.agent.user.service.UserService;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
public class AuthController {
    private final UserService users;
    private final EmailVerificationService verification;

    /**
     * 获取当前已登录用户的信息。
     */
    @GetMapping("/me")
    public SessionUser me() {
        return users.currentUser();
    }

    /**
     * 更新当前登录用户的名字与头像；头像地址由通用图片上传接口返回，确认保存时才写入账号。
     */
    @PutMapping("/me")
    public SessionUser updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        return users.updateProfile(StpUtil.getLoginIdAsLong(), request.username(), request.avatarUrl());
    }

    /**
     * 向指定邮箱发送验证码，支持注册与找回密码两种用途。
     */
    @PostMapping("/email-code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void emailCode(@Valid @RequestBody EmailRequest request) {
        VerificationPurpose purpose = parseEmailCodePurpose(request.purpose());
        if (purpose == VerificationPurpose.RESET_PASSWORD) {
            users.requireActiveByEmail(request.email());
        }
        verification.send(request.email(), purpose);
    }

    /**
     * 向当前登录用户的注册邮箱发送修改密码验证码。
     */
    @PostMapping("/password/email-code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePasswordEmailCode() {
        verification.send(users.currentUser().email(), VerificationPurpose.CHANGE_PASSWORD);
    }

    /**
     * 校验邮箱验证码并注册普通用户，返回新用户信息。
     */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public SessionUser register(@Valid @RequestBody RegisterRequest request) {
        users.assertEmailAvailable(request.email());
        verification.verifyAndConsume(request.email(), request.code(), VerificationPurpose.REGISTER);
        return users.createRegularUser(request.username(), request.email(), request.password());
    }

    /**
     * 校验邮箱和密码，建立登录会话并返回用户信息。
     */
    @PostMapping("/login")
    public SessionUser login(@Valid @RequestBody LoginRequest request) {
        SessionUser user = users.authenticate(request.email(), request.password());
        if (StpUtil.isLogin()) {
            StpUtil.logout(); // 同一浏览器重新登录时废弃旧凭证，不复用 Session ID。
        }
        StpUtil.login(user.id(), new SaLoginModel().setIsLastingCookie(false));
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

    /**
     * 修改当前登录用户的密码，需校验发送到注册邮箱的验证码。
     * 修改成功后所有会话被强制下线，需重新登录。
     */
    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        SessionUser current = users.currentUser();
        verification.verifyAndConsume(current.email(), request.code(), VerificationPurpose.CHANGE_PASSWORD);
        users.changePassword(current.id(), request.password());
    }

    /**
     * 找回密码：校验邮箱验证码后重置为新密码。
     */
    @PostMapping("/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody PasswordResetRequest request) {
        UserAccount account = users.requireActiveByEmail(request.email());
        verification.verifyAndConsume(request.email(), request.code(), VerificationPurpose.RESET_PASSWORD);
        users.changePassword(account.id(), request.password());
    }

    /**
     * 公共验证码接口仅允许注册与找回密码用途；修改密码验证码走受保护的专属接口。
     */
    private VerificationPurpose parseEmailCodePurpose(String raw) {
        if (raw == null || raw.isBlank()) {
            return VerificationPurpose.REGISTER;
        }
        String value = raw.strip();
        if ("register".equalsIgnoreCase(value)) {
            return VerificationPurpose.REGISTER;
        }
        if ("reset-password".equalsIgnoreCase(value)) {
            return VerificationPurpose.RESET_PASSWORD;
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "不支持的验证码用途");
    }

}
