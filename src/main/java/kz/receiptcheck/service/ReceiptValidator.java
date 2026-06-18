package kz.receiptcheck.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import kz.receiptcheck.client.KaspiReceiptData;
import kz.receiptcheck.parser.KaspiDateTimes;
import kz.receiptcheck.web.dto.VerificationStatus;
import org.springframework.stereotype.Component;

/**
 * Stateless business-rule checks applied to verified receipt data. Each method returns the
 * rejecting {@link VerificationStatus} when a rule fails, or empty when it passes.
 */
@Component
public class ReceiptValidator {

    /**
     * Validates the seller. IIN/BIN is preferred (unique per seller); seller name is a weaker
     * fallback. When neither is requested, no seller check is performed.
     */
    public Optional<VerificationStatus> checkSeller(KaspiReceiptData data, String iin, String sellerName) {
        if (iin != null && !iin.isBlank()) {
            if (data.iinBin() == null || !iin.trim().equals(data.iinBin().trim())) {
                return Optional.of(VerificationStatus.REJECTED_IIN_MISMATCH);
            }
            return Optional.empty();
        }
        if (sellerName != null && !sellerName.isBlank()) {
            if (data.sellerName() == null
                    || !data.sellerName().trim().equalsIgnoreCase(sellerName.trim())) {
                return Optional.of(VerificationStatus.REJECTED_SELLER_MISMATCH);
            }
        }
        return Optional.empty();
    }

    /** Rejects receipts older than {@code maxAgeDays}. Unknown sale dates are not treated as old. */
    public Optional<VerificationStatus> checkAge(LocalDateTime saleDateTime, int maxAgeDays) {
        if (saleDateTime == null) {
            return Optional.empty();
        }
        LocalDateTime cutoff = LocalDateTime.now(KaspiDateTimes.KASPI_ZONE).minusDays(maxAgeDays);
        return saleDateTime.isBefore(cutoff)
                ? Optional.of(VerificationStatus.REJECTED_TOO_OLD)
                : Optional.empty();
    }

    /**
     * Optional cross-check of the amount printed on the PDF against Kaspi's authoritative amount.
     * Only enforced when both are present.
     */
    public Optional<VerificationStatus> checkAmountConsistency(BigDecimal pdfAmount, BigDecimal kaspiAmount) {
        if (pdfAmount != null && kaspiAmount != null && pdfAmount.compareTo(kaspiAmount) != 0) {
            return Optional.of(VerificationStatus.REJECTED_AMOUNT_MISMATCH);
        }
        return Optional.empty();
    }

    /** Returns true when {@code amount} exceeds {@code price + maxOverpay} (no limit when null). */
    public boolean exceedsOverpay(BigDecimal amount, BigDecimal price, BigDecimal maxOverpay) {
        return maxOverpay != null && amount.compareTo(price.add(maxOverpay)) > 0;
    }

    /**
     * Confirms a transfer's recipient is one of the configured account names. When no names are
     * configured the check is skipped (returns empty). Matching is case-insensitive and trimmed.
     */
    public Optional<VerificationStatus> checkRecipient(String recipientName, List<String> accountNames) {
        if (accountNames == null || accountNames.isEmpty()) {
            return Optional.empty();
        }
        if (recipientName == null || recipientName.isBlank()) {
            return Optional.of(VerificationStatus.REJECTED_RECIPIENT_MISMATCH);
        }
        String normalized = recipientName.trim();
        boolean matches = accountNames.stream()
                .anyMatch(name -> name != null && name.trim().equalsIgnoreCase(normalized));
        return matches ? Optional.empty() : Optional.of(VerificationStatus.REJECTED_RECIPIENT_MISMATCH);
    }
}
