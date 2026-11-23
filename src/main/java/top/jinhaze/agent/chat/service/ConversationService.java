package top.jinhaze.agent.chat.service;

import lombok.extern.slf4j.Slf4j;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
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
@Slf4j
public class ConversationService {
    public static final int MAX_TITLE_CODEPOINTS = 40;
    private static final String DEFAULT_TITLE = "新对话";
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
            throw ApiException.of(log, HttpStatus.BAD_REQUEST, "对话列表分页参数无效");
        }
    }

    @Transactional
    public Conversation create(long userId) {
        ChatConversation conversation = new ChatConversation();
        conversation.setUserId(userId);
        conversation.setTitle(DEFAULT_TITLE);
        // 时间列不显式写值：交给数据库 CURRENT_TIMESTAMP(3) 生成，与全表时间基准一致
        // （连接串声明 connectionTimeZone=UTC，Java now() 可能差一个时区）。
        conversations.insert(conversation);
        // 主键由 insert 回填；时间仅供响应展示（前端不用于排序），无需再回查数据库。
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.MILLIS);
        conversation.setCreatedAt(now);
        conversation.setUpdatedAt(now);
        return toConversation(conversation);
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
            throw ApiException.of(log, HttpStatus.CONFLICT, "这段对话已被其他请求更新，请重新打开对话后再试");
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

        String title = question.codePointCount(0, question.length()) > MAX_TITLE_CODEPOINTS
                ? question.substring(0, question.offsetByCodePoints(0, MAX_TITLE_CODEPOINTS)) + "…" : question;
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
            throw ApiException.of(log, HttpStatus.NOT_FOUND, "对话不存在或无权访问");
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
