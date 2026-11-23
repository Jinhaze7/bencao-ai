package top.jinhaze.agent.chat.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class ConversationTitleService {
    private static final Logger log = LoggerFactory.getLogger(ConversationTitleService.class);
    private final ChatService chat;
    private final ConversationService conversations;
    private final ConversationEvents events;

    public ConversationTitleService(ChatService chat, ConversationService conversations, ConversationEvents events) {
        this.chat = chat;
        this.conversations = conversations;
        this.events = events;
    }

    @Async("conversationTitleExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void generate(ConversationService.FirstTurnSaved firstTurn) {
        try {
            String title = normalizeTitle(chat.generateTitle(firstTurn.question()));
            if (title.isEmpty() || title.equals(firstTurn.fallbackTitle())) return;
            // 通过另一个Bean提交独立短事务后再推送，模型调用不占用数据库事务。
            if (conversations.updateGeneratedTitle(firstTurn.conversationId(), firstTurn.userId(),
                    firstTurn.fallbackTitle(), title)) {
                events.titleUpdated(firstTurn.userId(), firstTurn.conversationId(), title);
            }
        } catch (RuntimeException exception) {
            // 标题失败不影响已成功保存的问答，也不在后续轮次重试覆盖标题。
            log.warn("对话标题生成失败，保留现有标题：conversationId={}, error={}",
                    firstTurn.conversationId(), exception.getClass().getSimpleName());
        }
    }

    static String normalizeTitle(String value) {
        if (value == null) return "";
        String title = value.strip().lines().filter(line -> !line.isBlank()).findFirst().orElse("").strip();
        title = title.replaceFirst("^(?:标题|Title)\\s*[:：]\\s*", "")
                .replaceAll("^[\\s\"'“”‘’`#]+|[\\s\"'“”‘’`]+$", "").strip();
        return title.codePointCount(0, title.length()) > ConversationService.MAX_TITLE_CODEPOINTS
                ? title.substring(0, title.offsetByCodePoints(0, ConversationService.MAX_TITLE_CODEPOINTS)) + "…" : title;
    }
}
