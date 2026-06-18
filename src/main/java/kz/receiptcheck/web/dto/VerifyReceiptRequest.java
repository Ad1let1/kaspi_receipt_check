package kz.receiptcheck.web.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/**
 * JSON request body for {@code POST /api/v1/receipts/verify}. Exactly one of
 * {@code fileUrl} / {@code fileBase64} must be supplied. The multipart variant of
 * the endpoint takes the PDF as a part instead and reuses the same parameters.
 */
public record VerifyReceiptRequest(
        String fileUrl,
        String fileBase64,
        @NotBlank(message = "userId is required") String userId,
        @Positive(message = "price must be positive") BigDecimal price,
        @Pattern(regexp = "\\d{12}", message = "iin must be 12 digits") String iin,
        String sellerName,
        Boolean useBalance,
        @Positive(message = "maxAgeDays must be positive") Integer maxAgeDays,
        @Positive(message = "maxOverpay must be positive") BigDecimal maxOverpay) {

    @AssertTrue(message = "Exactly one of fileUrl or fileBase64 must be provided")
    public boolean isExactlyOneSource() {
        boolean hasUrl = fileUrl != null && !fileUrl.isBlank();
        boolean hasBase64 = fileBase64 != null && !fileBase64.isBlank();
        return hasUrl ^ hasBase64;
    }
}
