package kz.receiptcheck.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for the outbound call to Kaspi's receipt verification service
 * (the undocumented {@code receipt.kaspi.kz} endpoint behind the QR code).
 */
@ConfigurationProperties(prefix = "kaspi.receipt")
public record KaspiClientProperties(
        String baseUrl,
        Duration connectTimeout,
        Duration readTimeout,
        int retryAttempts,
        Duration retryDelay) {

    public KaspiClientProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://receipt.kaspi.kz";
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofSeconds(5);
        }
        if (readTimeout == null) {
            readTimeout = Duration.ofSeconds(10);
        }
        if (retryAttempts < 0) {
            retryAttempts = 0;
        }
        if (retryDelay == null) {
            retryDelay = Duration.ofSeconds(1);
        }
    }
}
