package kz.receiptcheck.parser;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Data extracted locally from the receipt PDF.
 *
 * @param extTranId    Kaspi transaction id ({@code extTranId}) - the check number
 * @param rawSaleDate  the {@code sale_date} value exactly as it appeared in the QR URL,
 *                     forwarded verbatim to Kaspi
 * @param saleDateTime parsed sale date (Almaty local time), or {@code null} if unparseable
 * @param pdfAmount    amount printed on the PDF, used for an optional cross-check, or {@code null}
 */
public record ParsedReceipt(
        String extTranId,
        String rawSaleDate,
        LocalDateTime saleDateTime,
        BigDecimal pdfAmount) {
}
