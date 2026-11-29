package top.jinhaze.agent.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateAdminRequest(
        @NotBlank @Size(max = 64) String username,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank String password) {}
