package kz.receiptcheck.service;

import java.math.BigDecimal;

/**
 * Internal, transport-agnostic verification request. Built by the controller from either
 * the multipart or JSON variant so the service never sees web types.
 *
 * @param pdfBytes   raw PDF content (already downloaded/decoded and size-checked)
 * @param userId     caller-supplied user identifier
 * @param price      minimum required amount in tenge
 * @param iin        seller IIN/BIN to validate against (preferred), or {@code null}
 * @param sellerName seller name to validate against when {@code iin} is absent, or {@code null}
 * @param useBalance accumulate underpayments toward {@code price} instead of rejecting
 * @param maxAgeDays maximum receipt age in days
 * @param maxOverpay maximum allowed overpayment above {@code price}, or {@code null} for no limit
 */
public record VerifyReceiptCommand(
        byte[] pdfBytes,
        String userId,
        BigDecimal price,
        String iin,
        String sellerName,
        boolean useBalance,
        int maxAgeDays,
        BigDecimal maxOverpay) {
}
