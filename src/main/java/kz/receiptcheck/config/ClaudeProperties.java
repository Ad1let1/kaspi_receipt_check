package kz.receiptcheck.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for the Claude vision API used to extract data from image-only
 * transfer receipts. {@code apiKey} falls back to the {@code ANTHROPIC_API_KEY}
 * environment variable when blank.
 */
@ConfigurationProperties(prefix = "claude")
public record ClaudeProperties(String apiKey, String model, long maxTokens) {

    public ClaudeProperties {
        if (model == null || model.isBlank()) {
            model = "claude-opus-4-8";
        }
        if (maxTokens <= 0) {
            maxTokens = 1024;
        }
    }

    public boolean hasExplicitApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }
}
