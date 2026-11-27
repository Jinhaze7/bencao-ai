package top.jinhaze.agent.chat.controller;

import io.agentscope.core.message.AssistantMessage;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import top.jinhaze.agent.chat.service.ChatService;
import top.jinhaze.agent.chat.service.ConversationEvents;
import top.jinhaze.agent.chat.service.ConversationService;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.common.TraceIdFilter;
import top.jinhaze.agent.config.properties.AgentProperties;

@RestController
@RequestMapping("/api/chat")
@SaCheckRole("0")
@RequiredArgsConstructor
@Slf4j
public class ChatController {
    static final int MAX_QUESTION_LENGTH = 4000;
    private static final int PAGE_SIZE = 20;
    private static final int LOG_EXCERPT_LENGTH = 100;
    private final ChatService chat;
    private final ConversationService conversations;
    private final AgentProperties properties;
    private final ConversationEvents events;
    private final ObjectMapper json;
    /**
     * 获取聊天模型名称及模型服务是否已配置的状态。
     */
    @GetMapping
    public ChatState state() {
        return new ChatState(properties.model(), properties.configured());
    }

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
    public ConversationService.ConversationPage list(@RequestParam(name = "cursor", required = false) String cursor) {
        return conversations.page(StpUtil.getLoginIdAsLong(), cursor, PAGE_SIZE);
    }

    /**
     * 为当前用户创建一段新对话。
     */
    @PostMapping("/conversations")
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationService.Conversation create() {
        return conversations.create(StpUtil.getLoginIdAsLong());
    }

    /**
     * 获取当前用户指定对话的基本信息及历史消息。
     */
    @GetMapping("/conversations/{id}")
    public ConversationService.ConversationDetail detail(@PathVariable long id) {
        return conversations.detail(id, StpUtil.getLoginIdAsLong());
    }

    /**
     * 向当前用户的指定对话发送消息，结合历史上下文生成回复并保存本轮问答。
     */
    @PostMapping("/conversations/{id}/messages")
    public ChatResponse chat(@PathVariable long id, @Valid @RequestBody ChatRequest request) {
        long userId = StpUtil.getLoginIdAsLong();
        var context = conversations.context(id, userId, properties.maxHistoryTurns());
        String question = request.message().strip();
        log.info("收到普通问答请求：conversationId={}, userId={}, historyTurns={}, questionLen={}, question={}",
                id, userId, context.messages().size() / 2, question.length(), excerpt(question));
        List<Msg> input = buildInput(context, question);
        // 模型网络调用在数据库事务之外，成功后再原子保存完整问答。
        String reply = chat.reply(input);
        conversations.appendTurn(id, userId, context.lastSeq(), question, reply);
        log.info("普通问答完成：conversationId={}, userId={}, replyLen={}", id, userId, reply.length());
        return new ChatResponse(reply);
    }

    /** 逐段推送回答；只有完整生成且保存成功后才发送 done。 */
    @PostMapping(value = "/conversations/{id}/messages/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<StreamingResponseBody> stream(@PathVariable long id,
            @Valid @RequestBody ChatRequest request) {
        long userId = StpUtil.getLoginIdAsLong();
        // 在进入异步线程和提交响应前验证对话归属。
        var context = conversations.context(id, userId, properties.maxHistoryTurns());
        String question = request.message().strip();
        log.info("收到流式问答请求：conversationId={}, userId={}, historyTurns={}, questionLen={}, question={}",
                id, userId, context.messages().size() / 2, question.length(), excerpt(question));
        List<Msg> input = buildInput(context, question);
        // StreamingResponseBody 在异步线程执行，MDC 上下文不会自动传递，这里手动恢复 traceId。
        String traceId = MDC.get(TraceIdFilter.MDC_KEY);
        StreamingResponseBody body = output -> {
            if (traceId != null) MDC.put(TraceIdFilter.MDC_KEY, traceId);
            try {
                send(output, "ready", "connected");
                String reply = chat.streamReply(input, delta -> send(output, "delta", new StreamDelta(delta)));
                conversations.appendTurn(id, userId, context.lastSeq(), question, reply);
                log.info("流式问答完成：conversationId={}, userId={}, replyLen={}", id, userId, reply.length());
                send(output, "done", new ChatResponse(reply));
            } catch (RuntimeException exception) {
                int status = exception instanceof ApiException failure ? failure.status().value() : 500;
                String message = exception instanceof ApiException
                        ? exception.getMessage() : "回答生成或保存失败，请稍后重试。";
                log.error("流式问答失败：conversationId={}, userId={}, questionLen={}",
                        id, userId, question.length(), exception);
                send(output, "error", new StreamError(status, message));
            } finally {
                if (traceId != null) MDC.remove(TraceIdFilter.MDC_KEY);
            }
        };
        return ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM)
                .header("X-Accel-Buffering", "no")
                .header("Cache-Control", "no-store").body(body);
    }

    private List<Msg> buildInput(ConversationService.Context context, String question) {
        List<Msg> input = new ArrayList<>();
        for (var message : context.messages()) {
            input.add("user".equals(message.role()) ? new UserMessage(message.content())
                    : new AssistantMessage(message.content()));
        }
        input.add(new UserMessage(question));
        return input;
    }

    private void send(OutputStream output, String event, Object data) {
        try {
            output.write(("event: " + event + "\ndata: " + json.writeValueAsString(data) + "\n\n")
                    .getBytes(StandardCharsets.UTF_8));
            output.flush();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** 截断并压缩日志中的文本，避免超长内容刷屏或误记敏感信息。 */
    private static String excerpt(String text) {
        String stripped = text == null ? "" : text.replaceAll("\\s+", " ").strip();
        return stripped.length() <= LOG_EXCERPT_LENGTH ? stripped : stripped.substring(0, LOG_EXCERPT_LENGTH) + "…";
    }

    /**
     * 删除当前用户的指定对话及其历史消息。
     */
    @DeleteMapping("/conversations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        conversations.delete(id, StpUtil.getLoginIdAsLong());
    }

    public record ChatRequest(@NotBlank(message = "问题不能为空")
            @Size(max = MAX_QUESTION_LENGTH, message = "问题最多4000个字符") String message) {}
    public record ChatResponse(String reply) {}
    public record StreamDelta(String delta) {}
    public record StreamError(int status, String message) {}
    public record ChatState(String model, boolean configured) {}
}
