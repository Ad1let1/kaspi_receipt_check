package kz.receiptcheck.util;

import java.math.BigDecimal;

/** Parsing of tenge amounts that may use spaces as thousands separators and a decimal comma. */
public final class Amounts {

    private Amounts() {
    }

    /**
     * Normalises a raw amount token (e.g. {@code "1 000,50"} or {@code "1000.50"}) into a
     * {@link BigDecimal}, returning {@code null} if it cannot be parsed.
     */
    public static BigDecimal normalize(String raw) {
        if (raw == null) {
            return null;
        }
        // Strip all whitespace, including non-breaking spaces (U+00A0) Kaspi uses as separators.
        String cleaned = raw.replaceAll("[\\s\\u00A0]", "").replace(',', '.');
        if (cleaned.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(cleaned);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
