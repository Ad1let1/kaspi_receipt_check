package kz.receiptcheck.service;

/** Signals that a concurrent request registered the same receipt first. */
public class DuplicateReceiptException extends RuntimeException {

    private final String checkNumber;

    public DuplicateReceiptException(String checkNumber) {
        super("Receipt already registered: " + checkNumber);
        this.checkNumber = checkNumber;
    }

    public String getCheckNumber() {
        return checkNumber;
    }
}
