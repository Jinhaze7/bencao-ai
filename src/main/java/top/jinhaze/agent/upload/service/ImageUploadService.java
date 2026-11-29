package top.jinhaze.agent.upload.service;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Arrays;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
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
import top.jinhaze.agent.config.properties.EasyImageProperties;
import top.jinhaze.agent.upload.dto.UploadedImage;

@Service
@Slf4j
public class ImageUploadService {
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
            throw new ApiException(HttpStatus.BAD_REQUEST, "请选择图片文件");
        }
        byte[] bytes = readBytes(file);
        if (properties.token() == null || properties.token().isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "图片上传尚未配置，请联系系统管理员");
        }

        // 文件内容以 MIME 魔数识别，不信任客户端提供的扩展名和 Content-Type。
        ImageFormat format = detectFormat(bytes);
        String storageName = UUID.randomUUID() + "." + format.extension();
        JsonNode response = postImage(bytes, format, storageName);
        String url = extractUrl(response);
        // 删除图床地址中的用户信息片段，避免重复存储敏感信息。
        return new UploadedImage(url, storageName, bytes.length, format.contentType());
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "无法读取图片，请重新选择文件");
        }
    }

    private JsonNode postImage(byte[] bytes, ImageFormat format, String storageName) {
        var resource = new ByteArrayResource(bytes) {
            @Override
            public String getFilename() { return storageName; }
        };
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(format.contentType()));
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("token", properties.token());
        form.add("image", new HttpEntity<>(resource, headers));
        try {
            return client.post().uri(properties.uploadUrl())
                    .contentType(MediaType.MULTIPART_FORM_DATA).accept(MediaType.APPLICATION_JSON)
                    .body(form).retrieve().body(JsonNode.class);
        } catch (ResourceAccessException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof HttpTimeoutException) {
                    throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "图片上传超时，请稍后重试");
                }
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "暂时无法连接图床，请稍后重试");
        } catch (RestClientException exception) {
            // 不透传图床响应体或异常堆栈，避免泄露 Token。
            throw new ApiException(HttpStatus.BAD_GATEWAY, "图床服务异常，请稍后重试");
        }
    }

    private String extractUrl(JsonNode response) {
        if (response == null || response.path("code").asInt() != 200
                || !"success".equals(response.path("result").asText())) {
            if (response != null && "API Closed".equalsIgnoreCase(response.path("message").asText())) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "图床尚未开启 API 上传，请联系系统管理员");
            }
            throw new ApiException(HttpStatus.BAD_GATEWAY, "图床未接受图片，请检查图床配置或稍后重试");
        }
        String url = response.path("url").asText();
        try {
            if (url.isBlank()) throw new IllegalArgumentException();
            URI image = URI.create(url);
            // 有些图床返回 /i/... 这样的相对路径，需要基于上传端点补全站点地址。
            if (!image.isAbsolute()) image = properties.uploadUrl().resolve(image);
            if (image.getHost() == null || image.getUserInfo() != null
                    || !("http".equalsIgnoreCase(image.getScheme()) || "https".equalsIgnoreCase(image.getScheme()))) {
                throw new IllegalArgumentException();
            }
            return image.toASCIIString();
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "图床返回了无效的图片地址");
        }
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
        throw new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "仅支持 PNG、JPEG、GIF、WebP 图片");
    }

    private record ImageFormat(String extension, String contentType) {}
}
