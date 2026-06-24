package kz.receiptcheck.parser;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.temporal.ChronoField;

/** Parsing helpers for Kaspi's {@code sale_date} format, e.g. {@code 2024-04-02 19:19:38.061000}. */
public final class KaspiDateTimes {

    /** Kaspi receipts are stamped in Almaty local time. */
    public static final ZoneId KASPI_ZONE = ZoneId.of("Asia/Almaty");

    private static final DateTimeFormatter SALE_DATE = new DateTimeFormatterBuilder()
            .appendPattern("yyyy-MM-dd HH:mm:ss")
            .optionalStart()
            .appendFraction(ChronoField.NANO_OF_SECOND, 1, 9, true)
            .optionalEnd()
            .toFormatter();

    private KaspiDateTimes() {
    }

    /** Parses a {@code sale_date} string, returning {@code null} if it does not match. */
    public static LocalDateTime parseOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().replace('T', ' ');
        try {
            return LocalDateTime.parse(normalized, SALE_DATE);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
