package kz.receiptcheck.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Source-agnostic input to {@link PaymentRegistrationService} - the common shape produced by
 * both the fiscal (QR) and transfer (OCR) paths once their own checks have passed.
 *
 * @param checkNumber   unique receipt identifier (extTranId or transfer receipt number)
 * @param amount        authoritative amount in tenge
 * @param companyName   seller name (fiscal) or recipient name (transfer)
 * @param iinBin        seller IIN/BIN, or {@code null} for transfers
 * @param paymentMethod e.g. "Kaspi Gold"
 * @param saleDateTime  receipt date (Almaty local), or {@code null} if unknown
 * @param userId        caller-supplied user identifier
 * @param price         minimum required amount
 * @param useBalance    accumulate partial payments toward {@code price}
 * @param maxAgeDays    maximum receipt age in days
 * @param maxOverpay    max allowed overpayment above {@code price}, or {@code null} for no limit
 */
public record RegistrationCommand(
        String checkNumber,
        BigDecimal amount,
        String companyName,
        String iinBin,
        String paymentMethod,
        LocalDateTime saleDateTime,
        String userId,
        BigDecimal price,
        boolean useBalance,
        int maxAgeDays,
        BigDecimal maxOverpay) {
}
