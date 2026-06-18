package kz.receiptcheck.exception;

/** The supplied file exceeds the configured size limit. Maps to HTTP 413. */
public class FileTooLargeException extends RuntimeException {

    public FileTooLargeException(String message) {
        super(message);
    }
}
