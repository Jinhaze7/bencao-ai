package top.jinhaze.agent.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import top.jinhaze.agent.chat.service.WebSearchMode;

public record ChatRequest(
        @NotBlank(message = "问题不能为空")
        @Size(max = 4000, message = "问题不能超过4000个字符") String message,
        WebSearchMode webSearch) {}
