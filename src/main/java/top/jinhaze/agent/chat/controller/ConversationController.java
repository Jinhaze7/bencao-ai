package top.jinhaze.agent.chat.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import top.jinhaze.agent.chat.dto.Conversation;
import top.jinhaze.agent.chat.dto.ConversationDetail;
import top.jinhaze.agent.chat.dto.ConversationPage;
import top.jinhaze.agent.chat.dto.RenameRequest;
import top.jinhaze.agent.chat.service.ConversationEvents;
import top.jinhaze.agent.chat.service.ConversationService;
import top.jinhaze.agent.user.model.UserRole;

@RestController
@RequestMapping("/api/chat")
@SaCheckRole(UserRole.SA_ROLE_REGULAR)
@RequiredArgsConstructor
public class ConversationController {
    private static final int PAGE_SIZE = 20;
    private final ConversationService conversations;
    private final ConversationEvents events;

    /**
     * 建立当前用户的 SSE 连接，实时接收对话标题更新事件。
     */
    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> events() {
        return ResponseEntity.ok().header("X-Accel-Buffering", "no")
                .body(events.subscribe(StpUtil.getLoginIdAsLong()));
    }

    /**
     * 分页获取当前用户的对话列表，按最近更新时间倒序；cursor 为空时返回第一页。
     */
    @GetMapping("/conversations")
    public ConversationPage list(@RequestParam(name = "cursor", required = false) String cursor) {
        return conversations.page(StpUtil.getLoginIdAsLong(), cursor, PAGE_SIZE);
    }

    /**
     * 为当前用户创建一段新对话。
     */
    @PostMapping("/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    public Conversation create() {
        return conversations.create(StpUtil.getLoginIdAsLong());
    }

    /**
     * 获取当前用户指定对话的基本信息及历史消息。
     */
    @GetMapping("/conversations/{id}")
    public ConversationDetail detail(@PathVariable long id) {
        return conversations.detail(id, StpUtil.getLoginIdAsLong());
    }

    /**
     * 重命名当前用户的指定对话。
     */
    @PatchMapping("/conversations/{id}")
    public Conversation rename(@PathVariable long id, @Valid @RequestBody RenameRequest request) {
        return conversations.rename(id, StpUtil.getLoginIdAsLong(), request.title());
    }

    /**
     * 删除当前用户的指定对话及其历史消息。
     */
    @DeleteMapping("/conversations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        conversations.delete(id, StpUtil.getLoginIdAsLong());
    }
}
