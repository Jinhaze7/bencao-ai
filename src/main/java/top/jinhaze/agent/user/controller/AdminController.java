package top.jinhaze.agent.user.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.annotation.SaMode;
import cn.dev33.satoken.stp.StpUtil;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import top.jinhaze.agent.user.dto.CreateAdminRequest;
import top.jinhaze.agent.user.dto.ResetPasswordRequest;
import top.jinhaze.agent.user.dto.UserSummary;
import top.jinhaze.agent.user.model.SessionUser;
import top.jinhaze.agent.user.model.UserRole;
import top.jinhaze.agent.user.service.UserService;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {
    private final UserService users;

    /**
     * 由超级管理员创建管理员账号，并返回新管理员信息。
     */
    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @SaCheckRole(UserRole.SA_ROLE_SUPER_ADMIN)
    public SessionUser create(@Valid @RequestBody CreateAdminRequest request) {
        return users.createAdministrator(request.username(), request.email(), request.password());
    }

    /**
     * 管理员查看全部用户列表。
     */
    @GetMapping("/users")
    @SaCheckRole(value = {UserRole.SA_ROLE_SUPER_ADMIN, UserRole.SA_ROLE_ADMIN}, mode = SaMode.OR)
    public List<UserSummary> list() {
        return users.listUsers();
    }

    /**
     * 管理员重置指定用户的登录密码。
     */
    @PutMapping("/users/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SaCheckRole(value = {UserRole.SA_ROLE_SUPER_ADMIN, UserRole.SA_ROLE_ADMIN}, mode = SaMode.OR)
    public void resetPassword(@PathVariable long id, @Valid @RequestBody ResetPasswordRequest request) {
        users.resetPassword(StpUtil.getLoginIdAsLong(), id, request.password());
    }

}
