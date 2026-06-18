package kz.receiptcheck.exception;

/** Thrown when the check number cannot be extracted from the uploaded PDF. */
public class ReceiptParseException extends RuntimeException {

    public ReceiptParseException(String message) {
        super(message);
    }

    public ReceiptParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
