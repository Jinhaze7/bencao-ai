package top.jinhaze.agent.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Size(max = 64) String username,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank String password,
        @NotBlank @Pattern(regexp = "[0-9]{6}", message = "验证码必须为6位数字") String code) {}
