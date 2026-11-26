package top.jinhaze.agent.user.controller;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.annotation.SaMode;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import top.jinhaze.agent.user.model.SessionUser;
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
    @SaCheckRole("1")
    public SessionUser create(@Valid @RequestBody CreateAdminRequest request) {
        return users.createAdministrator(request.username(), request.email(), request.password());
    }

    /**
     * 管理员查看全部用户列表。
     */
    @GetMapping("/users")
    @SaCheckRole(value = {"1", "2"}, mode = SaMode.OR)
    public List<UserService.UserSummary> list() {
        return users.listUsers();
    }

    /**
     * 管理员重置指定用户的登录密码。
     */
    @PutMapping("/users/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SaCheckRole(value = {"1", "2"}, mode = SaMode.OR)
    public void resetPassword(@PathVariable long id, @Valid @RequestBody ResetPasswordRequest request) {
        users.resetPassword(StpUtil.getLoginIdAsLong(), id, request.password());
    }

    public record CreateAdminRequest(
            @NotBlank @Size(max = 64) String username,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password) {}

    public record ResetPasswordRequest(
            @NotBlank @Size(min = 8, max = 72) String password) {}
}
