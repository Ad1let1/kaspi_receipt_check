package kz.receiptcheck.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Controls the {@code retryAfter} value advertised to clients on a transient
 * Kaspi failure, mirroring the reference service's {@code retry_after} contract.
 */
@ConfigurationProperties(prefix = "app.retry")
public record AppRetryProperties(int retryAfterSeconds) {

    public AppRetryProperties {
        if (retryAfterSeconds <= 0) {
            retryAfterSeconds = 5;
        }
    }
}
