package top.jinhaze.agent.chat.controller;

import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.stp.StpUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.message.AssistantMessage;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import jakarta.validation.Valid;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import top.jinhaze.agent.chat.dto.ChatRequest;
import top.jinhaze.agent.chat.dto.ChatResponse;
import top.jinhaze.agent.chat.dto.Context;
import top.jinhaze.agent.chat.dto.GeneratedAnswer;
import top.jinhaze.agent.chat.dto.Message;
import top.jinhaze.agent.chat.dto.RegenerateRequest;
import top.jinhaze.agent.chat.dto.StreamDelta;
import top.jinhaze.agent.chat.dto.StreamError;
import top.jinhaze.agent.chat.service.ChatService;
import top.jinhaze.agent.chat.service.ConversationService;
import top.jinhaze.agent.chat.service.WebSearchMode;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.common.TextUtils;
import top.jinhaze.agent.common.TraceIdFilter;
import top.jinhaze.agent.config.properties.AgentProperties;
import top.jinhaze.agent.user.model.UserRole;

@RestController
@RequestMapping("/api/chat")
@SaCheckRole(UserRole.SA_ROLE_REGULAR)
@RequiredArgsConstructor
@Slf4j
public class ChatMessageController {
    private static final int LOG_EXCERPT_LENGTH = 100;
    private final ChatService chat;
    private final ConversationService conversations;
    private final AgentProperties properties;
    private final ObjectMapper json;

    /**
     * 向当前用户的指定对话发送消息，结合历史上下文生成回复并保存本轮问答。
     */
    @PostMapping("/conversations/{id}/messages")
    public ChatResponse chat(@PathVariable long id, @Valid @RequestBody ChatRequest request) {
        long userId = StpUtil.getLoginIdAsLong();
        var context = conversations.context(id, userId, properties.maxHistoryTurns());
        String question = request.message().strip();
        WebSearchMode mode = request.webSearch() == null ? WebSearchMode.AUTO : request.webSearch();
        log.info("收到普通问答请求：conversationId={}, userId={}, historyTurns={}, questionLen={}, webSearch={}, question={}",
                id, userId, context.messages().size() / 2, question.length(), mode, TextUtils.excerpt(question, LOG_EXCERPT_LENGTH));
        List<Msg> input = buildInput(context, question);
        // 模型网络调用在数据库事务之外，成功后再原子保存完整问答。
        GeneratedAnswer answer = chat.reply(input, mode);
        conversations.appendTurn(id, userId, context.lastSeq(), question, answer.reply(), answer.citations());
        log.info("普通问答完成：conversationId={}, userId={}, replyLen={}, citations={}",
                id, userId, answer.reply().length(), answer.citations().size());
        return new ChatResponse(answer.reply(), answer.citations());
    }

    /** 逐段推送回答；只有完整生成且保存成功后才发送 done。 */
    @PostMapping(value = "/conversations/{id}/messages/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<StreamingResponseBody> stream(@PathVariable long id,
            @Valid @RequestBody ChatRequest request) {
        long userId = StpUtil.getLoginIdAsLong();
        // 在进入异步线程和提交响应前验证对话归属。
        var context = conversations.context(id, userId, properties.maxHistoryTurns());
        String question = request.message().strip();
        WebSearchMode mode = request.webSearch() == null ? WebSearchMode.AUTO : request.webSearch();
        log.info("收到流式问答请求：conversationId={}, userId={}, historyTurns={}, questionLen={}, webSearch={}, question={}",
                id, userId, context.messages().size() / 2, question.length(), mode, TextUtils.excerpt(question, LOG_EXCERPT_LENGTH));
        List<Msg> input = buildInput(context, question);
        // StreamingResponseBody 在异步线程执行，MDC 上下文不会自动传递，这里手动恢复 traceId。
        String traceId = MDC.get(TraceIdFilter.MDC_KEY);
        StreamingResponseBody body = output -> {
            if (traceId != null) MDC.put(TraceIdFilter.MDC_KEY, traceId);
            try {
                send(output, "ready", "connected");
                GeneratedAnswer answer = chat.streamReply(input, mode,
                        delta -> send(output, "delta", new StreamDelta(delta)));
                conversations.appendTurn(id, userId, context.lastSeq(), question, answer.reply(), answer.citations());
                log.info("流式问答完成：conversationId={}, userId={}, replyLen={}, citations={}",
                        id, userId, answer.reply().length(), answer.citations().size());
                send(output, "done", new ChatResponse(answer.reply(), answer.citations()));
            } catch (RuntimeException exception) {
                int status = exception instanceof ApiException failure ? failure.status().value() : 500;
                String message = exception instanceof ApiException
                        ? exception.getMessage() : "回答生成或保存失败，请稍后重试。";
                log.error("流式问答失败：conversationId={}, userId={}, questionLen={}",
                        id, userId, question.length(), exception);
                send(output, "error", new StreamError(status, message, traceId));
            } finally {
                if (traceId != null) MDC.remove(TraceIdFilter.MDC_KEY);
            }
        };
        return ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM)
                .header("X-Accel-Buffering", "no")
                .header("Cache-Control", "no-store").body(body);
    }

    /** 重新生成当前对话最后一条回答，并在原地替换旧回答后逐段推送。 */
    @PostMapping(value = "/conversations/{id}/regenerate/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<StreamingResponseBody> regenerateStream(@PathVariable long id,
            @RequestBody RegenerateRequest request) {
        long userId = StpUtil.getLoginIdAsLong();
        var context = conversations.regenerateContext(id, userId);
        WebSearchMode mode = request.webSearch() == null ? WebSearchMode.AUTO : request.webSearch();
        log.info("收到重新生成请求：conversationId={}, userId={}, historyTurns={}, webSearch={}",
                id, userId, context.input().size() / 2, mode);
        List<Msg> input = buildMessages(context.input());
        String traceId = MDC.get(TraceIdFilter.MDC_KEY);
        StreamingResponseBody body = output -> {
            if (traceId != null) MDC.put(TraceIdFilter.MDC_KEY, traceId);
            try {
                send(output, "ready", "connected");
                GeneratedAnswer answer = chat.streamReply(input, mode,
                        delta -> send(output, "delta", new StreamDelta(delta)));
                conversations.replaceAssistant(id, userId, context.replaceFromSeq(), context.expectedMaxSeq(),
                        answer.reply(), answer.citations());
                log.info("重新生成完成：conversationId={}, userId={}, replyLen={}, citations={}",
                        id, userId, answer.reply().length(), answer.citations().size());
                send(output, "done", new ChatResponse(answer.reply(), answer.citations()));
            } catch (RuntimeException exception) {
                int status = exception instanceof ApiException failure ? failure.status().value() : 500;
                String message = exception instanceof ApiException
                        ? exception.getMessage() : "回答生成或保存失败，请稍后重试。";
                log.error("重新生成失败：conversationId={}, userId={}", id, userId, exception);
                send(output, "error", new StreamError(status, message, traceId));
            } finally {
                if (traceId != null) MDC.remove(TraceIdFilter.MDC_KEY);
            }
        };
        return ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM)
                .header("X-Accel-Buffering", "no")
                .header("Cache-Control", "no-store").body(body);
    }

    private List<Msg> buildInput(Context context, String question) {
        List<Msg> input = buildMessages(context.messages());
        input.add(new UserMessage(question));
        return input;
    }

    private List<Msg> buildMessages(List<Message> history) {
        List<Msg> input = new ArrayList<>();
        for (var message : history) {
            input.add("user".equals(message.role()) ? new UserMessage(message.content())
                    : new AssistantMessage(message.content()));
        }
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
}
