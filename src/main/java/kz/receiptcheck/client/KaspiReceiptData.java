package kz.receiptcheck.client;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Authoritative receipt data returned by Kaspi's verification service.
 *
 * @param checkNumber    the transaction id ({@code extTranId})
 * @param amount         payment amount in tenge (authoritative)
 * @param sellerName     seller name ({@code title}), may be {@code null}
 * @param iinBin         seller IIN/BIN, may be {@code null}
 * @param paymentMethod  e.g. "Kaspi Gold", may be {@code null}
 * @param saleDate       sale date if Kaspi reports it, may be {@code null}
 */
public record KaspiReceiptData(
        String checkNumber,
        BigDecimal amount,
        String sellerName,
        String iinBin,
        String paymentMethod,
        OffsetDateTime saleDate) {
}
