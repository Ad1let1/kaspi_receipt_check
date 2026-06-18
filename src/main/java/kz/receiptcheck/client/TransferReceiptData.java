package kz.receiptcheck.client;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Data extracted from an image-only Kaspi P2P transfer receipt via the Claude vision API.
 *
 * @param isTransferReceipt whether the document actually looks like a Kaspi transfer receipt
 * @param checkNumber       receipt number ("№ квитанции") - unique per transfer
 * @param amount            transferred amount in tenge
 * @param recipientName     recipient ("Перевод клиенту") - should be the seller's account
 * @param senderName        sender ("Отправитель")
 * @param source            funding source ("Откуда"), e.g. "Kaspi Gold"
 * @param saleDateTime      transfer date/time (Astana local), or {@code null} if unparseable
 */
public record TransferReceiptData(
        boolean isTransferReceipt,
        String checkNumber,
        BigDecimal amount,
        String recipientName,
        String senderName,
        String source,
        LocalDateTime saleDateTime) {
}
