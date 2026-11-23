package top.jinhaze.agent.rag;

import static org.junit.jupiter.api.Assertions.*;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import top.jinhaze.agent.common.ApiException;

class EmbeddingClientTest {
    private HttpServer server;
    private String response = "{\"data\":[{\"index\":1,\"embedding\":[0,1]},{\"index\":0,\"embedding\":[1,0]}]}";
    private int status = 200;
    private final AtomicReference<String> request = new AtomicReference<>();
    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/embeddings", exchange -> {
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }
    @AfterEach void stop() { server.stop(0); }
    private EmbeddingClient client(String key) {
        return new EmbeddingClient(new RagProperties(true, 2, key,
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/", "test-embedding",
                Duration.ofSeconds(2), 100, 20, 2, 0.5, 1000), RestClient.builder());
    }
    @Test void restoresProviderIndexOrderAndSendsModelAndInput() {
        assertEquals(List.of(List.of(1.0, 0.0), List.of(0.0, 1.0)), client("secret").embed(List.of("甲", "乙")));
        assertTrue(request.get().contains("test-embedding"));
        assertTrue(request.get().contains("\"dimensions\":2"));
        assertTrue(request.get().contains("甲"));
    }
    @Test void rejectsMalformedDuplicateZeroAndInconsistentVectors() {
        for (String body : List.of("{}", "not-json",
                "{\"data\":[{\"index\":0,\"embedding\":[0,0]}]}",
                "{\"data\":[{\"embedding\":[1,0]}]}",
                "{\"data\":[{\"index\":0,\"embedding\":[\"bad\",1]}]}")) {
            response = body;
            assertThrows(ApiException.class, () -> client("secret").embed(List.of("question")));
        }
        response = "{\"data\":[{\"index\":0,\"embedding\":[1]},{\"index\":0,\"embedding\":[1]}]}";
        assertThrows(ApiException.class, () -> client("secret").embed(List.of("a", "b")));
        response = "{\"data\":[{\"index\":0,\"embedding\":[1]},{\"index\":1,\"embedding\":[1,0]}]}";
        assertThrows(ApiException.class, () -> client("secret").embed(List.of("a", "b")));
    }
    @Test void hidesProviderErrorsAndRejectsMissingKeyBeforeRequest() {
        assertEquals(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                assertThrows(ApiException.class, () -> client("").embed(List.of("question"))).status());
        assertNull(request.get());
        response = "secret"; status = 401;
        var error = assertThrows(ApiException.class, () -> client("secret").embed(List.of("question")));
        assertFalse(error.getMessage().contains("secret"));
    }
}
