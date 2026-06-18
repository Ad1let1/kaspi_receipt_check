package kz.receiptcheck.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import kz.receiptcheck.client.KaspiReceiptData;
import kz.receiptcheck.web.dto.VerificationStatus;
import org.junit.jupiter.api.Test;

class ReceiptValidatorTest {

    private final ReceiptValidator validator = new ReceiptValidator();

    private KaspiReceiptData data(String iin, String seller, BigDecimal amount) {
        return new KaspiReceiptData("QR1", amount, seller, iin, "Kaspi Gold", null);
    }

    @Test
    void iinMatchPasses() {
        var result = validator.checkSeller(data("123456789012", "ИП АЛИБЕКОВ", BigDecimal.TEN),
                "123456789012", null);
        assertThat(result).isEmpty();
    }

    @Test
    void iinMismatchRejected() {
        var result = validator.checkSeller(data("999999999999", "ИП АЛИБЕКОВ", BigDecimal.TEN),
                "123456789012", null);
        assertThat(result).contains(VerificationStatus.REJECTED_IIN_MISMATCH);
    }

    @Test
    void iinTakesPriorityAndMissingKaspiIinIsRejected() {
        var result = validator.checkSeller(data(null, "ИП АЛИБЕКОВ", BigDecimal.TEN),
                "123456789012", "ИП АЛИБЕКОВ");
        assertThat(result).contains(VerificationStatus.REJECTED_IIN_MISMATCH);
    }

    @Test
    void sellerNameMatchPassesWhenNoIin() {
        var result = validator.checkSeller(data(null, "ИП АЛИБЕКОВ", BigDecimal.TEN),
                null, "ип алибеков");
        assertThat(result).isEmpty();
    }

    @Test
    void sellerNameMismatchRejected() {
        var result = validator.checkSeller(data(null, "ИП АЛИБЕКОВ", BigDecimal.TEN),
                null, "ТОО РОГА");
        assertThat(result).contains(VerificationStatus.REJECTED_SELLER_MISMATCH);
    }

    @Test
    void noSellerCriteriaPasses() {
        var result = validator.checkSeller(data(null, null, BigDecimal.TEN), null, null);
        assertThat(result).isEmpty();
    }

    @Test
    void oldReceiptRejected() {
        LocalDateTime old = LocalDateTime.now().minusDays(30);
        assertThat(validator.checkAge(old, 14)).contains(VerificationStatus.REJECTED_TOO_OLD);
    }

    @Test
    void recentReceiptPasses() {
        LocalDateTime recent = LocalDateTime.now().minusDays(3);
        assertThat(validator.checkAge(recent, 14)).isEmpty();
    }

    @Test
    void unknownSaleDateNotTreatedAsOld() {
        assertThat(validator.checkAge(null, 14)).isEmpty();
    }

    @Test
    void amountConsistencyMismatchRejected() {
        var result = validator.checkAmountConsistency(new BigDecimal("999"), new BigDecimal("1000"));
        assertThat(result).contains(VerificationStatus.REJECTED_AMOUNT_MISMATCH);
    }

    @Test
    void amountConsistencyPassesWhenEqualOrUnknown() {
        assertThat(validator.checkAmountConsistency(new BigDecimal("1000.00"), new BigDecimal("1000")))
                .isEmpty();
        assertThat(validator.checkAmountConsistency(null, new BigDecimal("1000"))).isEmpty();
    }

    @Test
    void overpayDetectedAgainstLimit() {
        assertThat(validator.exceedsOverpay(new BigDecimal("1600"),
                new BigDecimal("1000"), new BigDecimal("500"))).isTrue();
        assertThat(validator.exceedsOverpay(new BigDecimal("1400"),
                new BigDecimal("1000"), new BigDecimal("500"))).isFalse();
    }

    @Test
    void overpayNeverExceedsWhenNoLimit() {
        assertThat(validator.exceedsOverpay(new BigDecimal("999999"),
                new BigDecimal("1000"), null)).isFalse();
    }

    @Test
    void recipientMatchPassesCaseInsensitively() {
        assertThat(validator.checkRecipient("Чамсия Р.", List.of("чамсия р."))).isEmpty();
    }

    @Test
    void recipientMismatchRejected() {
        assertThat(validator.checkRecipient("Кто-то Другой", List.of("Чамсия Р.")))
                .contains(VerificationStatus.REJECTED_RECIPIENT_MISMATCH);
    }

    @Test
    void recipientCheckSkippedWhenNoAccountsConfigured() {
        assertThat(validator.checkRecipient("Кто угодно", List.of())).isEmpty();
    }

    @Test
    void missingRecipientRejectedWhenAccountsConfigured() {
        assertThat(validator.checkRecipient(null, List.of("Чамсия Р.")))
                .contains(VerificationStatus.REJECTED_RECIPIENT_MISMATCH);
    }
}
