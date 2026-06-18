package kz.receiptcheck.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings for the P2P transfer-receipt (OCR) path.
 *
 * @param accountNames          accepted recipient account names; the transfer must have
 *                              been sent to one of these. Empty disables the check.
 * @param rejectOnTamperSuspicion reject receipts that fail the tamper heuristics
 */
@ConfigurationProperties(prefix = "app.transfer")
public record AppTransferProperties(List<String> accountNames, boolean rejectOnTamperSuspicion) {

    public AppTransferProperties {
        accountNames = accountNames == null ? List.of() : List.copyOf(accountNames);
    }
}
