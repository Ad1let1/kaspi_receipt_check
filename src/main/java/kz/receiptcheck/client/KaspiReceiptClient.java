package kz.receiptcheck.client;

import kz.receiptcheck.client.exception.KaspiReceiptNotFoundException;
import kz.receiptcheck.client.exception.KaspiTransientException;

/**
 * Boundary to Kaspi's (undocumented) receipt verification service. Kept as an
 * interface so the transport/parsing strategy can change without touching callers,
 * and so it can be mocked in tests.
 */
public interface KaspiReceiptClient {

    /**
     * Fetches authoritative receipt data from Kaspi.
     *
     * @param checkNumber receipt number used for logging and error reporting
     * @param kaspiPath   full URL path to call, e.g. {@code /web/fiscal?i=...} or {@code /web?extTranId=...}
     * @throws KaspiReceiptNotFoundException if Kaspi has no record of the receipt (permanent)
     * @throws KaspiTransientException       on a retry-safe failure (5xx/timeout/network)
     */
    KaspiReceiptData fetch(String checkNumber, String kaspiPath);
}
