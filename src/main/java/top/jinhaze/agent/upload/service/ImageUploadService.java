package top.jinhaze.agent.upload.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;
import top.jinhaze.agent.common.ApiException;
import top.jinhaze.agent.config.EasyImageProperties;

@Service
public class ImageUploadService {
    public static final int MAX_FILE_SIZE = 10 * 1024 * 1024;
    private static final Logger log = LoggerFactory.getLogger(ImageUploadService.class);
    private final EasyImageProperties properties;
    private final RestClient client;

    public ImageUploadService(EasyImageProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build());
        factory.setReadTimeout(properties.timeout());
        this.client = builder.requestFactory(factory).build();
    }

    public UploadedImage upload(MultipartFile file) {
        if (file.isEmpty()) {
            log.warn("Business exception: status=BAD_REQUEST, message=请选择图片文件");
            throw new ApiException(HttpStatus.BAD_REQUEST, "请选择图片文件");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            log.warn("Business exception: status=PAYLOAD_TOO_LARGE, message=图片不能超过 10 MB");
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "图片不能超过 10 MB");
        }
        byte[] bytes;
        try (InputStream input = file.getInputStream()) {
            bytes = input.readNBytes(MAX_FILE_SIZE + 1);
        } catch (IOException exception) {
            log.warn("Business exception: status=BAD_REQUEST, message=无法读取图片，请重新选择文件");
            throw new ApiException(HttpStatus.BAD_REQUEST, "无法读取图片，请重新选择文件");
        }
        if (bytes.length > MAX_FILE_SIZE) {
            log.warn("Business exception: status=PAYLOAD_TOO_LARGE, message=图片不能超过 10 MB");
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "图片不能超过 10 MB");
        }
        ImageFormat format = detectFormat(bytes);
        if (properties.token() == null || properties.token().isBlank()) {
            log.error("Business exception: status=SERVICE_UNAVAILABLE, message=图片上传尚未配置，请联系系统管理员");
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "图片上传尚未配置，请联系系统管理员");
        }

        // 文件名及 MIME 由内容签名决定，不信任客户端的扩展名和 Content-Type。
        String storageName = UUID.randomUUID() + "." + format.extension();
        var resource = new ByteArrayResource(bytes) {
            @Override
            public String getFilename() { return storageName; }
        };
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(format.contentType()));
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("token", properties.token());
        form.add("image", new HttpEntity<>(resource, headers));
        JsonNode response;
        try {
            response = client.post().uri(properties.uploadUrl())
                    .contentType(MediaType.MULTIPART_FORM_DATA).accept(MediaType.APPLICATION_JSON)
                    .body(form).retrieve().body(JsonNode.class);
        } catch (ResourceAccessException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof HttpTimeoutException) {
                    log.error("Business exception: status=GATEWAY_TIMEOUT, message=图片上传超时，请稍后重试");
                    throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "图片上传超时，请稍后重试");
                }
            }
            log.error("Business exception: status=BAD_GATEWAY, message=暂时无法连接图床，请稍后重试");
            throw new ApiException(HttpStatus.BAD_GATEWAY, "暂时无法连接图床，请稍后重试");
        } catch (RestClientException exception) {
            // 不透传上游响应、请求体或异常堆栈，避免泄露 Token。
            log.warn("图床上传请求失败：type={}", exception.getClass().getSimpleName());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "图床服务异常，请稍后重试");
        }
        if (response == null || response.path("code").asInt() != 200
                || !"success".equals(response.path("result").asText())) {
            if (response != null && "API Closed".equalsIgnoreCase(response.path("message").asText())) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "图床尚未开启 API 上传，请联系系统管理员");
            }
            log.warn("图床拒绝上传：code={}", response == null ? "empty" : response.path("code").asInt());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "图床未接受图片，请检查图床配置或稍后重试");
        }
        String url = response.path("url").asText();
        try {
            if (url.isBlank()) throw new IllegalArgumentException();
            URI image = URI.create(url);
            // 部分自建图床未配置完整域名，会返回 /i/...；基于上传端点补齐站点地址。
            if (!image.isAbsolute()) image = properties.uploadUrl().resolve(image);
            if (image.getHost() == null || image.getUserInfo() != null
                    || !("http".equalsIgnoreCase(image.getScheme()) || "https".equalsIgnoreCase(image.getScheme()))) {
                throw new IllegalArgumentException();
            }
            url = image.toASCIIString();
        } catch (IllegalArgumentException exception) {
            log.error("Business exception: status=BAD_GATEWAY, message=图床返回了无效的图片地址");
            throw new ApiException(HttpStatus.BAD_GATEWAY, "图床返回了无效的图片地址");
        }
        // 删除链接具有管理能力，不返回给浏览器。
        return new UploadedImage(url, storageName, bytes.length, format.contentType());
    }

    private static ImageFormat detectFormat(byte[] bytes) {
        if (bytes.length >= 8 && Arrays.equals(Arrays.copyOf(bytes, 8),
                new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10})) {
            return new ImageFormat("png", "image/png");
        }
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xff && (bytes[1] & 0xff) == 0xd8 && (bytes[2] & 0xff) == 0xff) {
            return new ImageFormat("jpg", "image/jpeg");
        }
        if (bytes.length >= 6 && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F'
                && bytes[3] == '8' && (bytes[4] == '7' || bytes[4] == '9') && bytes[5] == 'a') {
            return new ImageFormat("gif", "image/gif");
        }
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return new ImageFormat("webp", "image/webp");
        }
        log.warn("Business exception: status=UNSUPPORTED_MEDIA_TYPE, message=仅支持 PNG、JPEG、GIF、WebP 图片");
        throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "仅支持 PNG、JPEG、GIF、WebP 图片");
    }

    private record ImageFormat(String extension, String contentType) {}
    public record UploadedImage(String url, String name, long size, String contentType) {}
}
