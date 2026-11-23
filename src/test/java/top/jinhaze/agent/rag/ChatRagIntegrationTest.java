package top.jinhaze.agent.rag;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import top.jinhaze.agent.chat.exception.ChatException;
import top.jinhaze.agent.chat.service.ChatService;
import top.jinhaze.agent.config.AgentProperties;

class ChatRagIntegrationTest {
    @Test void bothAnswerPathsRetrieveBeforeGenerationButTitleDoesNot() {
        var rag = mock(RagService.class);
        var model = mock(OpenAIChatModel.class);
        var properties = new AgentProperties("", "https://example.test/v1", "test", "system", 10, Duration.ofSeconds(1));
        var service = new ChatService(model, properties, rag);
        List<Msg> history = List.of(new UserMessage("question"));
        when(rag.augmentPrompt("system", history)).thenReturn("augmented");
        assertThrows(ChatException.class, () -> service.reply(history));
        assertThrows(ChatException.class, () -> service.streamReply(history, delta -> fail("must not stream")));
        verify(rag, times(2)).augmentPrompt("system", history);
        clearInvocations(rag);
        assertThrows(ChatException.class, () -> service.generateTitle("question"));
        verifyNoInteractions(rag, model);
    }
}
