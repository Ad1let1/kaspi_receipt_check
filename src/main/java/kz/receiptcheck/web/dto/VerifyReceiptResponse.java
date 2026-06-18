package kz.receiptcheck.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;

/**
 * Response body for a verification attempt. {@code null} fields are omitted.
 * {@code retryAfter} is populated only for {@link VerificationStatus#TRANSIENT_KASPI_ERROR}
 * and is the stable, language-independent signal that a retry is safe.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record VerifyReceiptResponse(
        VerificationStatus status,
        String message,
        String checkNumber,
        BigDecimal amount,
        String companyName,
        String paymentMethod,
        BigDecimal balance,
        BigDecimal due,
        String previousUserId,
        Integer retryAfter) {

    public static Builder builder(VerificationStatus status) {
        return new Builder(status);
    }

    /** Returns a builder pre-populated with this response's values, for small tweaks. */
    public Builder toBuilder() {
        return new Builder(status)
                .message(message)
                .checkNumber(checkNumber)
                .amount(amount)
                .companyName(companyName)
                .paymentMethod(paymentMethod)
                .balance(balance)
                .due(due)
                .previousUserId(previousUserId)
                .retryAfter(retryAfter);
    }

    public static final class Builder {
        private final VerificationStatus status;
        private String message;
        private String checkNumber;
        private BigDecimal amount;
        private String companyName;
        private String paymentMethod;
        private BigDecimal balance;
        private BigDecimal due;
        private String previousUserId;
        private Integer retryAfter;

        private Builder(VerificationStatus status) {
            this.status = status;
            this.message = status.defaultMessage();
        }

        public Builder message(String message) {
            this.message = message;
            return this;
        }

        public Builder checkNumber(String checkNumber) {
            this.checkNumber = checkNumber;
            return this;
        }

        public Builder amount(BigDecimal amount) {
            this.amount = amount;
            return this;
        }

        public Builder companyName(String companyName) {
            this.companyName = companyName;
            return this;
        }

        public Builder paymentMethod(String paymentMethod) {
            this.paymentMethod = paymentMethod;
            return this;
        }

        public Builder balance(BigDecimal balance) {
            this.balance = balance;
            return this;
        }

        public Builder due(BigDecimal due) {
            this.due = due;
            return this;
        }

        public Builder previousUserId(String previousUserId) {
            this.previousUserId = previousUserId;
            return this;
        }

        public Builder retryAfter(Integer retryAfter) {
            this.retryAfter = retryAfter;
            return this;
        }

        public VerifyReceiptResponse build() {
            return new VerifyReceiptResponse(status, message, checkNumber, amount, companyName,
                    paymentMethod, balance, due, previousUserId, retryAfter);
        }
    }
}
