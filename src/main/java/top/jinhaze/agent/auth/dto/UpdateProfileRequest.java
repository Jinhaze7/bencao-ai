package top.jinhaze.agent.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank @Size(max = 64) String username,
        @Size(max = 2048) String avatarUrl) {}
