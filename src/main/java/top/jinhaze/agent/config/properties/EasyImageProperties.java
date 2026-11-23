package top.jinhaze.agent.config.properties;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.easyimage")
public record EasyImageProperties(URI uploadUrl, String token, Duration timeout) {
    public EasyImageProperties {
        if (uploadUrl == null || uploadUrl.getHost() == null || uploadUrl.getUserInfo() != null
                || !("http".equalsIgnoreCase(uploadUrl.getScheme()) || "https".equalsIgnoreCase(uploadUrl.getScheme()))) {
            throw new IllegalArgumentException("app.easyimage.upload-url 必须是有效的 HTTP(S) 地址");
        }
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("app.easyimage.timeout 必须大于 0");
        }
    }
}
