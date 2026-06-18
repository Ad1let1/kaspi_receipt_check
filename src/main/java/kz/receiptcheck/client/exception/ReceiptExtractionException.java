package kz.receiptcheck.client.exception;

/**
 * A retry-safe failure extracting data from a transfer receipt via the Claude API
 * (network error, rate limit, overload, timeout). The receipt is neither registered
 * nor charged; the caller should retry shortly.
 */
public class ReceiptExtractionException extends RuntimeException {

    public ReceiptExtractionException(String message, Throwable cause) {
        super(message, cause);
    }

    public ReceiptExtractionException(String message) {
        super(message);
    }
}
