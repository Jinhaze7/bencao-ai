package top.jinhaze.agent.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RenameRequest(
        @NotBlank(message = "标题不能为空")
        @Size(max = 40, message = "标题不能超过40个字符") String title) {}
