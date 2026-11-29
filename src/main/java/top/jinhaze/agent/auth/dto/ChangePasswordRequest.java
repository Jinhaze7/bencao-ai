package top.jinhaze.agent.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ChangePasswordRequest(
        @NotBlank String password,
        @NotBlank @Pattern(regexp = "[0-9]{6}", message = "验证码必须为6位数字") String code) {}
