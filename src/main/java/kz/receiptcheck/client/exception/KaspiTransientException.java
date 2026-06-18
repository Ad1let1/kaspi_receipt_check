package kz.receiptcheck.client.exception;

/**
 * A retry-safe failure talking to Kaspi (5xx after the in-client retry, timeout,
 * or connection error). The receipt is neither registered nor charged; the caller
 * should retry after {@code retryAfter} seconds.
 */
public class KaspiTransientException extends RuntimeException {

    public KaspiTransientException(String message, Throwable cause) {
        super(message, cause);
    }

    public KaspiTransientException(String message) {
        super(message);
    }
}
