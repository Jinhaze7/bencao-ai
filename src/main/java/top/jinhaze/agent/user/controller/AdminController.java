package top.jinhaze.agent.user.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import cn.dev33.satoken.annotation.SaCheckRole;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import top.jinhaze.agent.user.model.SessionUser;
import top.jinhaze.agent.user.service.UserService;

@RestController
@RequestMapping("/api/admin")
@SaCheckRole("1")
@RequiredArgsConstructor
public class AdminController {
    private final UserService users;

    /**
     * 由超级管理员创建管理员账号，并返回新管理员信息。
     */
    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public SessionUser create(@Valid @RequestBody CreateAdminRequest request) {
        return users.createAdministrator(request.username(), request.email(), request.password());
    }

    public record CreateAdminRequest(
            @NotBlank @Size(max = 64) String username,
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 8, max = 72) String password) {}
}
