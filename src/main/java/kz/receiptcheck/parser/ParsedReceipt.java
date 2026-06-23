package kz.receiptcheck.parser;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Data extracted locally from the receipt PDF.
 *
 * @param checkNumber  receipt number (from PDF text or URL params)
 * @param kaspiPath    URL path to call on receipt.kaspi.kz, e.g. {@code /web/fiscal?i=...}
 * @param saleDateTime parsed sale date/time, or {@code null} if unparseable
 * @param pdfAmount    amount printed on the PDF for optional cross-check, or {@code null}
 */
public record ParsedReceipt(
        String checkNumber,
        String kaspiPath,
        LocalDateTime saleDateTime,
        BigDecimal pdfAmount) {
}
