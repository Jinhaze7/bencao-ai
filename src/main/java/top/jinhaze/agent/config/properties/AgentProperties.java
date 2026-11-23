package top.jinhaze.agent.config.properties;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "agent")
public record AgentProperties(
        String apiKey,
        @NotBlank String baseUrl,
        @NotBlank String model,
        @NotBlank String systemPrompt,
        @Min(1) @Max(50) int maxHistoryTurns,
        Duration timeout) {

    public AgentProperties {
        if (timeout == null || timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("agent.timeout 必须大于 0");
        }
    }

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
