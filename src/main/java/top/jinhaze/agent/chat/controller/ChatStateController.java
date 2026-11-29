package top.jinhaze.agent.chat.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import top.jinhaze.agent.chat.dto.ChatState;
import top.jinhaze.agent.config.properties.AgentProperties;
import top.jinhaze.agent.config.properties.TavilyProperties;
import top.jinhaze.agent.user.model.UserRole;

@RestController
@RequestMapping("/api/chat")
@SaCheckRole(UserRole.SA_ROLE_REGULAR)
@RequiredArgsConstructor
public class ChatStateController {
    private final AgentProperties properties;
    private final TavilyProperties tavilyProperties;

    /**
     * 获取聊天模型名称、模型服务及联网搜索是否已配置的状态。
     */
    @GetMapping
    public ChatState state() {
        return new ChatState(properties.model(), properties.configured(), tavilyProperties.configured());
    }
}
