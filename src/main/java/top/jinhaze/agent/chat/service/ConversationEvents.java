package top.jinhaze.agent.chat.service;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class ConversationEvents {
    private final ConcurrentHashMap<Long, Set<SseEmitter>> connections = new ConcurrentHashMap<>();

    public SseEmitter subscribe(long userId) {
        var emitter = new SseEmitter(30 * 60_000L);
        connections.compute(userId, (id, current) -> {
            Set<SseEmitter> subscribers = current == null ? ConcurrentHashMap.newKeySet() : current;
            subscribers.add(emitter);
            return subscribers;
        });
        emitter.onCompletion(() -> remove(userId, emitter));
        emitter.onTimeout(() -> {
            remove(userId, emitter);
            emitter.complete();
        });
        emitter.onError(error -> remove(userId, emitter));
        send(userId, emitter, SseEmitter.event().name("ready").data("connected").reconnectTime(3_000));
        return emitter;
    }

    public void titleUpdated(long userId, long conversationId, String title) {
        Set<SseEmitter> subscribers = connections.get(userId);
        if (subscribers == null || subscribers.isEmpty()) return;
        for (SseEmitter emitter : subscribers) {
            send(userId, emitter, SseEmitter.event().name("conversation-title")
                    .data(new TitleUpdated(conversationId, title)));
        }
    }

    @Scheduled(fixedRate = 25_000)
    public void heartbeat() {
        connections.forEach((userId, subscribers) -> subscribers.forEach(
                emitter -> send(userId, emitter, SseEmitter.event().comment("heartbeat"))));
    }

    private void send(long userId, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException exception) {
            remove(userId, emitter);
            emitter.complete();
        }
    }

    private void remove(long userId, SseEmitter emitter) {
        connections.computeIfPresent(userId, (id, subscribers) -> {
            subscribers.remove(emitter);
            return subscribers.isEmpty() ? null : subscribers;
        });
    }

    public record TitleUpdated(long conversationId, String title) {}
}
