package top.jinhaze.agent.rag;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.sun.net.httpserver.HttpServer;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.client.RestClient;
import top.jinhaze.agent.chat.service.ChatService;
import top.jinhaze.agent.config.AgentProperties;

class AgentScopeRagFlowTest {

    @Test void actualAgentReceivesRetrievedContextBeforeNormalAndStreamAnswers() throws Exception {
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        var sentPrompt = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/embeddings", exchange -> {
            exchange.getRequestBody().readAllBytes();
            events.add("retrieve");
            byte[] body = "{\"data\":[{\"index\":0,\"embedding\":[1,0]}]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/v1/chat/completions", exchange -> {
            events.add("answer");
            sentPrompt.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String sse = "data: {\"id\":\"test\",\"object\":\"chat.completion.chunk\",\"model\":\"test\",\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":\"三个工作日 [1]\"},\"finish_reason\":null}]}\n\n"
                    + "data: {\"id\":\"test\",\"object\":\"chat.completion.chunk\",\"model\":\"test\",\"choices\":[{\"index\":0,\"delta\":{},\"finish_reason\":\"stop\"}]}\n\n"
                    + "data: [DONE]\n\n";
            byte[] body = sse.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1";
            var properties = new RagProperties(true, 2, "test", baseUrl, "embedding",
                    Duration.ofSeconds(3), 100, 20, 2, 0.5, 1000);
            var store = mock(PgVectorStore.class);
            when(store.hasDocuments()).thenReturn(true);
            when(store.search(List.of(1.0, 0.0))).thenReturn(List.of(new RagService.Hit(
                    "test", "policy.md", 1, 1.0, "退款需要三个工作日")));
            var rag = new RagService(properties, new EmbeddingClient(properties, RestClient.builder()), store);
            rag.upload(new MockMultipartFile("file", "policy.md", "text/plain", "退款需要三个工作日".getBytes(StandardCharsets.UTF_8)));
            var model = OpenAIChatModel.builder().apiKey("test").baseUrl(baseUrl).modelName("test").stream(true).build();
            var chat = new ChatService(model, new AgentProperties("test", baseUrl, "test", "system", 10, Duration.ofSeconds(5)), rag);
            List<Msg> messages = List.of(new UserMessage("退款多久？"));
            events.clear();
            assertEquals("三个工作日 [1]", chat.reply(messages));
            assertEquals(List.of("retrieve", "answer"), events);
            assertTrue(sentPrompt.get().contains("policy.md"));
            assertTrue(sentPrompt.get().contains("退款需要三个工作日"));
            events.clear();
            var streamed = new StringBuilder();
            assertEquals("三个工作日 [1]", chat.streamReply(messages, streamed::append));
            assertEquals("三个工作日 [1]", streamed.toString());
            assertEquals(List.of("retrieve", "answer"), events);
            events.clear();
            chat.generateTitle("退款多久？");
            assertEquals(List.of("answer"), events);
            assertFalse(sentPrompt.get().contains("policy.md"));
        } finally {
            server.stop(0);
        }
    }
}
