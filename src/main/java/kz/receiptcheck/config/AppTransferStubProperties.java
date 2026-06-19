package kz.receiptcheck.config;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Config for the stub transfer-receipt extractor, active when app.transfer.stub.enabled=true.
 * Set recipient-name to match your TRANSFER_ACCOUNT_NAMES so the recipient check passes.
 */
@ConfigurationProperties(prefix = "app.transfer.stub")
public record AppTransferStubProperties(
        boolean enabled,
        String checkNumber,
        BigDecimal amount,
        String recipientName,
        String senderName) {
}
