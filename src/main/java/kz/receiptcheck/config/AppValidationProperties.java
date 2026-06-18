package kz.receiptcheck.config;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Default business-validation parameters and upload limits for our service.
 * Per-request values (price, maxAge, ...) override these defaults.
 */
@ConfigurationProperties(prefix = "app.validation")
public record AppValidationProperties(
        BigDecimal defaultPrice,
        int defaultMaxAgeDays,
        long maxFileSizeBytes,
        Duration urlDownloadTimeout) {

    public AppValidationProperties {
        if (defaultPrice == null) {
            defaultPrice = new BigDecimal("1000");
        }
        if (defaultMaxAgeDays <= 0) {
            defaultMaxAgeDays = 14;
        }
        if (maxFileSizeBytes <= 0) {
            maxFileSizeBytes = 5L * 1024 * 1024;
        }
        if (urlDownloadTimeout == null) {
            urlDownloadTimeout = Duration.ofSeconds(10);
        }
    }
}
