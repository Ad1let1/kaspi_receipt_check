package kz.receiptcheck.client;

import kz.receiptcheck.client.exception.ReceiptExtractionException;

/**
 * Extracts structured data from an image-only Kaspi transfer receipt PDF. Kept as an
 * interface so the extraction backend (Claude vision today) can change without touching
 * callers, and so it can be mocked in tests.
 */
public interface TransferReceiptExtractor {

    /**
     * @param pdfBytes the receipt PDF
     * @throws ReceiptExtractionException on a retry-safe failure (network/rate-limit/timeout)
     */
    TransferReceiptData extract(byte[] pdfBytes);
}
