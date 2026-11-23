package top.jinhaze.agent.chat.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.jinhaze.agent.chat.entity.ChatConversation;
import top.jinhaze.agent.chat.entity.ChatMessage;
import top.jinhaze.agent.chat.mapper.ChatConversationMapper;
import top.jinhaze.agent.chat.mapper.ChatMessageMapper;
import top.jinhaze.agent.common.ApiException;

@Service
public class ConversationService {
    private static final Logger log = LoggerFactory.getLogger(ConversationService.class);
    private final ChatConversationMapper conversations;
    private final ChatMessageMapper messages;
    private final ApplicationEventPublisher events;

    public ConversationService(ChatConversationMapper conversations, ChatMessageMapper messages,
            ApplicationEventPublisher events) {
        this.conversations = conversations;
        this.messages = messages;
        this.events = events;
    }

    /**
     * 按 (updated_at, id) 复合键游标分页：cursor 为空时返回第一页，
     * 否则返回严格排在 cursor 之前的记录，保证对话中途有新活动时页序依然稳定。
     */
    public ConversationPage page(long userId, String cursor, int size) {
        LambdaQueryWrapper<ChatConversation> query = new LambdaQueryWrapper<ChatConversation>()
                .eq(ChatConversation::getUserId, userId)
                .orderByDesc(ChatConversation::getUpdatedAt)
                .orderByDesc(ChatConversation::getId);
        if (cursor != null && !cursor.isBlank()) {
            Cursor before = decodeCursor(cursor);
            query.and(w -> w.lt(ChatConversation::getUpdatedAt, before.updatedAt())
                    .or(o -> o.eq(ChatConversation::getUpdatedAt, before.updatedAt())
                            .lt(ChatConversation::getId, before.id())));
        }
        List<Conversation> fetched = conversations.selectList(query.last("LIMIT " + (size + 1)))
                .stream().map(this::toConversation).toList();
        boolean hasMore = fetched.size() > size;
        List<Conversation> items = hasMore ? fetched.subList(0, size) : fetched;
        return new ConversationPage(items, hasMore ? encodeCursor(items.getLast()) : null, hasMore);
    }

    private static String encodeCursor(Conversation conversation) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                (conversation.updatedAt().toString() + "|" + conversation.id()).getBytes(StandardCharsets.UTF_8));
    }

    private Cursor decodeCursor(String cursor) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            int separator = raw.lastIndexOf('|');
            if (separator <= 0) throw new IllegalArgumentException("malformed cursor");
            return new Cursor(LocalDateTime.parse(raw.substring(0, separator)), Long.parseLong(raw.substring(separator + 1)));
        } catch (RuntimeException e) {
            log.warn("Business exception: status=BAD_REQUEST, message=对话列表分页参数无效");
            throw new ApiException(HttpStatus.BAD_REQUEST, "对话列表分页参数无效");
        }
    }

    @Transactional
    public Conversation create(long userId) {
        ChatConversation conversation = new ChatConversation();
        conversation.setUserId(userId);
        conversations.insert(conversation);
        return requireOwned(conversation.getId(), userId, false);
    }

    @Transactional(readOnly = true)
    public ConversationDetail detail(long id, long userId) {
        Conversation conversation = requireOwned(id, userId, false);
        List<Message> history = messages.selectList(new LambdaQueryWrapper<ChatMessage>()
                        .eq(ChatMessage::getConversationId, id)
                        .orderByAsc(ChatMessage::getSeqNo))
                .stream().map(this::toMessage).toList();
        return new ConversationDetail(conversation, history);
    }

    @Transactional(readOnly = true)
    public Context context(long id, long userId, int maxTurns) {
        requireOwned(id, userId, false);
        List<Message> history = new ArrayList<>(messages.selectList(new LambdaQueryWrapper<ChatMessage>()
                        .eq(ChatMessage::getConversationId, id)
                        .orderByDesc(ChatMessage::getSeqNo)
                        .last("LIMIT " + (maxTurns * 2)))
                .stream().map(this::toMessage).toList());
        Collections.reverse(history);
        return new Context(history, history.isEmpty() ? 0 : history.getLast().seqNo());
    }

    @Transactional
    public void appendTurn(long id, long userId, int expectedSeq, String question, String answer) {
        requireOwned(id, userId, true);
        if (messages.maxSeqNo(id) != expectedSeq) {
            log.warn("Business exception: status=CONFLICT, message=这段对话已被其他请求更新，请重新打开对话后再试");
            throw new ApiException(HttpStatus.CONFLICT, "这段对话已被其他请求更新，请重新打开对话后再试");
        }
        ChatMessage userMessage = new ChatMessage();
        userMessage.setConversationId(id);
        userMessage.setSeqNo(expectedSeq + 1);
        userMessage.setRole("user");
        userMessage.setContent(question);
        messages.insert(userMessage);

        ChatMessage assistantMessage = new ChatMessage();
        assistantMessage.setConversationId(id);
        assistantMessage.setSeqNo(expectedSeq + 2);
        assistantMessage.setRole("assistant");
        assistantMessage.setContent(answer);
        messages.insert(assistantMessage);

        String title = question.codePointCount(0, question.length()) > 40
                ? question.substring(0, question.offsetByCodePoints(0, 40)) + "…" : question;
        conversations.touchTitle(id, userId, expectedSeq, title);
        if (expectedSeq == 0) {
            // 只有首轮成功提交后才异步生成标题，回滚或并发冲突均不会触发。
            events.publishEvent(new FirstTurnSaved(id, userId, question, title));
        }
    }

    @Transactional
    public boolean updateGeneratedTitle(long id, long userId, String expectedTitle, String title) {
        // 条件更新避免覆盖已经改变的标题；不改变对话的最近活动时间。
        return conversations.updateTitleIfMatches(id, userId, expectedTitle, title) == 1;
    }

    @Transactional
    public void delete(long id, long userId) {
        requireOwned(id, userId, true);
        conversations.delete(new LambdaQueryWrapper<ChatConversation>()
                .eq(ChatConversation::getId, id)
                .eq(ChatConversation::getUserId, userId));
    }

    private Conversation requireOwned(long id, long userId, boolean lock) {
        LambdaQueryWrapper<ChatConversation> query = new LambdaQueryWrapper<ChatConversation>()
                .eq(ChatConversation::getId, id)
                .eq(ChatConversation::getUserId, userId);
        if (lock) {
            query.last("FOR UPDATE");
        }
        ChatConversation conversation = conversations.selectOne(query);
        if (conversation == null) {
            log.warn("Business exception: status=NOT_FOUND, message=对话不存在或无权访问");
            throw new ApiException(HttpStatus.NOT_FOUND, "对话不存在或无权访问");
        }
        return toConversation(conversation);
    }

    private Conversation toConversation(ChatConversation conversation) {
        return new Conversation(conversation.getId(), conversation.getTitle(),
                conversation.getCreatedAt(), conversation.getUpdatedAt());
    }

    private Message toMessage(ChatMessage message) {
        return new Message(message.getId(), message.getSeqNo(), message.getRole(),
                message.getContent(), message.getCreatedAt());
    }

    public record Conversation(long id, String title, LocalDateTime createdAt, LocalDateTime updatedAt) {}
    public record ConversationPage(List<Conversation> items, String nextCursor, boolean hasMore) {}
    private record Cursor(LocalDateTime updatedAt, long id) {}
    public record Message(long id, int seqNo, String role, String content, LocalDateTime createdAt) {}
    public record ConversationDetail(Conversation conversation, List<Message> messages) {}
    public record Context(List<Message> messages, int lastSeq) {}
    public record FirstTurnSaved(long conversationId, long userId, String question, String fallbackTitle) {}
}
