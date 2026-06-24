package kz.receiptcheck.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Input to {@link PaymentRegistrationService} produced after receipt verification passes.
 *
 * @param checkNumber   unique receipt identifier (extTranId)
 * @param amount        authoritative amount in tenge
 * @param companyName   seller name
 * @param iinBin        seller IIN/BIN, may be {@code null}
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
