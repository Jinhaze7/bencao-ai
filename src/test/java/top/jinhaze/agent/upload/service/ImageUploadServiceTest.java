package top.jinhaze.agent.upload.service;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.client.RestClient;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.config.EasyImageProperties;

class ImageUploadServiceTest {
    private HttpServer server;
    private URI endpoint;
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<String> request = new AtomicReference<>();
    private String response = "{\"result\":\"success\",\"code\":200,\"url\":\"https://images.example/image.png\",\"del\":\"private-delete-url\"}";
    private int responseStatus = 200;
    private long delayMillis;

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/index.php", exchange -> {
            calls.incrementAndGet();
            request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
            try {
                if (delayMillis > 0) Thread.sleep(delayMillis);
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(responseStatus, bytes.length);
                exchange.getResponseBody().write(bytes);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        server.start();
        endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api/index.php");
    }

    @AfterEach
    void stopServer() { server.stop(0); }

    private ImageUploadService service(String token, Duration timeout) {
        return new ImageUploadService(new EasyImageProperties(endpoint, token, timeout), RestClient.builder());
    }

    private MockMultipartFile png() throws Exception {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB), "png", output);
        // 原文件名和 MIME 可以伪造；发送给图床的文件名和 MIME 必须由真实格式生成。
        return new MockMultipartFile("file", "untrusted.php", "application/octet-stream", output.toByteArray());
    }

    @Test
    void uploadsMultipartWithServerTokenAndReturnsOnlyPublicMetadata() throws Exception {
        var result = service("test-private-token", Duration.ofSeconds(2)).upload(png());
        assertEquals("https://images.example/image.png", result.url());
        assertTrue(result.name().endsWith(".png"));
        assertEquals("image/png", result.contentType());
        assertEquals(png().getSize(), result.size());
        assertTrue(request.get().contains("name=\"token\""));
        assertTrue(request.get().contains("test-private-token"));
        assertTrue(request.get().contains("name=\"image\""));
        assertTrue(request.get().contains("Content-Type: image/png"));
        assertFalse(request.get().contains("untrusted.php"));
        assertFalse(result.toString().contains("private-delete-url"));
        assertFalse(result.toString().contains("test-private-token"));
    }

    @Test
    void rejectsEmptyOversizedAndSvgBeforeCallingProvider() {
        var service = service("test-token", Duration.ofSeconds(2));
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ApiException.class,
                () -> service.upload(new MockMultipartFile("file", new byte[0]))).status());
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, assertThrows(ApiException.class,
                () -> service.upload(new MockMultipartFile("file", new byte[ImageUploadService.MAX_FILE_SIZE + 1]))).status());
        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, assertThrows(ApiException.class,
                () -> service.upload(new MockMultipartFile("file", "fake.png", "image/png", "<svg/>".getBytes()))).status());
        assertEquals(0, calls.get());
    }

    @Test
    void missingTokenReturnsServiceUnavailableWithoutCallingProvider() {
        ApiException error = assertThrows(ApiException.class, () -> service("", Duration.ofSeconds(2)).upload(png()));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.status());
        assertEquals(0, calls.get());
    }

    @Test
    void checksProviderBusinessFailureEvenWhenHttpStatusIs200() {
        response = "{\"result\":\"failed\",\"code\":403,\"message\":\"test-private-token invalid\"}";
        ApiException error = assertThrows(ApiException.class,
                () -> service("test-private-token", Duration.ofSeconds(2)).upload(png()));
        assertEquals(HttpStatus.BAD_GATEWAY, error.status());
        assertFalse(error.getMessage().contains("test-private-token"));
    }

    @Test
    void rejectsUnsafeReturnedUrl() {
        response = "{\"result\":\"success\",\"code\":200,\"url\":\"javascript:alert(1)\"}";
        assertEquals(HttpStatus.BAD_GATEWAY, assertThrows(ApiException.class,
                () -> service("test-token", Duration.ofSeconds(2)).upload(png())).status());
    }

    @Test
    void reportsDisabledProviderApiAsConfigurationError() {
        response = "{\"result\":\"failed\",\"code\":201,\"message\":\"API Closed\"}";
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, assertThrows(ApiException.class,
                () -> service("test-token", Duration.ofSeconds(2)).upload(png())).status());
    }

    @Test
    void resolvesRootRelativeImageUrlAgainstConfiguredProvider() throws Exception {
        response = "{\"result\":\"success\",\"code\":200,\"url\":\"/i/test.png\"}";
        assertEquals(endpoint.resolve("/i/test.png").toString(),
                service("test-token", Duration.ofSeconds(2)).upload(png()).url());
    }

    @Test
    void rejectsMissingImageUrlInsteadOfReturningUploadEndpoint() {
        response = "{\"result\":\"success\",\"code\":200}";
        assertEquals(HttpStatus.BAD_GATEWAY, assertThrows(ApiException.class,
                () -> service("test-token", Duration.ofSeconds(2)).upload(png())).status());
    }

    @Test
    void translatesProviderHttpFailure() {
        responseStatus = 500;
        response = "{\"secret\":\"test-private-token\"}";
        ApiException error = assertThrows(ApiException.class,
                () -> service("test-private-token", Duration.ofSeconds(2)).upload(png()));
        assertEquals(HttpStatus.BAD_GATEWAY, error.status());
        assertFalse(error.getMessage().contains("test-private-token"));
    }

    @Test
    void translatesMalformedJson() {
        response = "not json";
        assertEquals(HttpStatus.BAD_GATEWAY, assertThrows(ApiException.class,
                () -> service("test-token", Duration.ofSeconds(2)).upload(png())).status());
    }

    @Test
    void mapsTimeoutToGatewayTimeout() {
        delayMillis = 600;
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, assertThrows(ApiException.class,
                () -> service("test-token", Duration.ofMillis(150)).upload(png())).status());
    }
}
