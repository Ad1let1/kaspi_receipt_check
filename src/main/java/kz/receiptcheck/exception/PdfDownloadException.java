package kz.receiptcheck.exception;

/** A PDF supplied by URL could not be downloaded (timeout / error). Maps to HTTP 408. */
public class PdfDownloadException extends RuntimeException {

    public PdfDownloadException(String message, Throwable cause) {
        super(message, cause);
    }

    public PdfDownloadException(String message) {
        super(message);
    }
}
