package kz.receiptcheck.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;

/** Standard error envelope for protocol-level failures (4xx/5xx). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        Instant timestamp,
        int status,
        String message,
        List<String> details) {

    public static ErrorResponse of(int status, String message) {
        return new ErrorResponse(Instant.now(), status, message, null);
    }

    public static ErrorResponse of(int status, String message, List<String> details) {
        return new ErrorResponse(Instant.now(), status, message,
                details == null || details.isEmpty() ? null : details);
    }
}
