package kz.receiptcheck.exception;

/** The uploaded/supplied file is missing or not a PDF. Maps to HTTP 400. */
public class InvalidFileException extends RuntimeException {

    public InvalidFileException(String message) {
        super(message);
    }
}
