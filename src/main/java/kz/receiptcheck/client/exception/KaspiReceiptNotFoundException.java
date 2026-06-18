package kz.receiptcheck.client.exception;

/**
 * Kaspi has no record of the given transaction id (4xx / empty receipt page).
 * This is a permanent rejection - the receipt is treated as invalid/fake.
 */
public class KaspiReceiptNotFoundException extends RuntimeException {

    public KaspiReceiptNotFoundException(String checkNumber) {
        super("Kaspi has no record of receipt " + checkNumber);
    }
}
