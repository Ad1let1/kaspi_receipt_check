package kz.receiptcheck.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Accepted API keys for OUR endpoints, supplied via {@code app.security.api-keys}
 * (comma-separated env value). Validated against the {@code X-API-Key} header.
 */
@ConfigurationProperties(prefix = "app.security")
public record ApiKeyProperties(List<String> apiKeys) {

    public ApiKeyProperties {
        apiKeys = apiKeys == null ? List.of() : List.copyOf(apiKeys);
    }
}
