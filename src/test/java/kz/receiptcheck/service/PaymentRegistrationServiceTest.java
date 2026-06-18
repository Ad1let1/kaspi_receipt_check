package kz.receiptcheck.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import kz.receiptcheck.domain.ReceiptEntity;
import kz.receiptcheck.repository.ReceiptRepository;
import kz.receiptcheck.web.dto.VerificationStatus;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentRegistrationServiceTest {

    @Mock
    private ReceiptRepository receiptRepository;
    @Mock
    private BalanceService balanceService;

    private PaymentRegistrationService service;

    private static final String CHECK = "KKM1";

    @BeforeEach
    void setUp() {
        service = new PaymentRegistrationService(receiptRepository, balanceService, new ReceiptValidator());
    }

    private RegistrationCommand command(BigDecimal amount, BigDecimal price, boolean useBalance,
                                        BigDecimal maxOverpay, LocalDateTime saleDate) {
        return new RegistrationCommand(CHECK, amount, "ИП АЛИБЕКОВ", "123456789012", "Kaspi Gold",
                saleDate, "u1", price, useBalance, 14, maxOverpay);
    }

    @Test
    void registersValidReceipt() {
        when(receiptRepository.findByCheckNumber(CHECK)).thenReturn(Optional.empty());

        VerifyReceiptResponse response = service.register(
                command(new BigDecimal("1000"), new BigDecimal("1000"), true, null,
                        LocalDateTime.now().minusDays(1)));

        assertThat(response.status()).isEqualTo(VerificationStatus.VALID);
        verify(receiptRepository).saveAndFlush(any(ReceiptEntity.class));
    }

    @Test
    void detectsDuplicate() {
        ReceiptEntity existing = new ReceiptEntity(CHECK, "other", new BigDecimal("1000"),
                "ИП АЛИБЕКОВ", "123456789012", "Kaspi Gold", null, VerificationStatus.VALID);
        when(receiptRepository.findByCheckNumber(CHECK)).thenReturn(Optional.of(existing));

        VerifyReceiptResponse response = service.register(
                command(new BigDecimal("1000"), new BigDecimal("1000"), true, null, null));

        assertThat(response.status()).isEqualTo(VerificationStatus.DUPLICATE);
        assertThat(response.previousUserId()).isEqualTo("other");
        verify(receiptRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsOldReceipt() {
        when(receiptRepository.findByCheckNumber(CHECK)).thenReturn(Optional.empty());

        VerifyReceiptResponse response = service.register(
                command(new BigDecimal("1000"), new BigDecimal("1000"), true, null,
                        LocalDateTime.now().minusDays(40)));

        assertThat(response.status()).isEqualTo(VerificationStatus.REJECTED_TOO_OLD);
        verify(receiptRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsUnderpayWithoutBalance() {
        when(receiptRepository.findByCheckNumber(CHECK)).thenReturn(Optional.empty());

        VerifyReceiptResponse response = service.register(
                command(new BigDecimal("500"), new BigDecimal("1000"), false, null,
                        LocalDateTime.now().minusDays(1)));

        assertThat(response.status()).isEqualTo(VerificationStatus.REJECTED_UNDERPAY);
        verify(receiptRepository, never()).saveAndFlush(any());
        verify(balanceService, never()).addAndGet(any(), any());
    }

    @Test
    void accumulatesPartialPayment() {
        when(receiptRepository.findByCheckNumber(CHECK)).thenReturn(Optional.empty());
        when(balanceService.addAndGet("u1", new BigDecimal("500"))).thenReturn(new BigDecimal("500"));

        VerifyReceiptResponse response = service.register(
                command(new BigDecimal("500"), new BigDecimal("1000"), true, null,
                        LocalDateTime.now().minusDays(1)));

        assertThat(response.status()).isEqualTo(VerificationStatus.BALANCE_TOPPED_UP);
        assertThat(response.balance()).isEqualByComparingTo("500");
        assertThat(response.due()).isEqualByComparingTo("500");
        verify(receiptRepository).saveAndFlush(any(ReceiptEntity.class));
    }

    @Test
    void completesWhenBalanceReachesPrice() {
        when(receiptRepository.findByCheckNumber(CHECK)).thenReturn(Optional.empty());
        when(balanceService.addAndGet("u1", new BigDecimal("600"))).thenReturn(new BigDecimal("1100"));

        VerifyReceiptResponse response = service.register(
                command(new BigDecimal("600"), new BigDecimal("1000"), true, null,
                        LocalDateTime.now().minusDays(1)));

        assertThat(response.status()).isEqualTo(VerificationStatus.VALID);
        assertThat(response.due()).isEqualByComparingTo("0");
        verify(balanceService).reset("u1");
        verify(receiptRepository).saveAndFlush(any(ReceiptEntity.class));
    }

    @Test
    void rejectsOverpayBeyondLimit() {
        when(receiptRepository.findByCheckNumber(CHECK)).thenReturn(Optional.empty());

        VerifyReceiptResponse response = service.register(
                command(new BigDecimal("2000"), new BigDecimal("1000"), true, new BigDecimal("500"),
                        LocalDateTime.now().minusDays(1)));

        assertThat(response.status()).isEqualTo(VerificationStatus.REJECTED_OVERPAY);
        verify(receiptRepository, never()).saveAndFlush(any());
    }

    @Test
    void acceptsAnyOverpayWhenNoLimit() {
        when(receiptRepository.findByCheckNumber(CHECK)).thenReturn(Optional.empty());

        VerifyReceiptResponse response = service.register(
                command(new BigDecimal("9000"), new BigDecimal("1000"), true, null,
                        LocalDateTime.now().minusDays(1)));

        assertThat(response.status()).isEqualTo(VerificationStatus.VALID);
    }
}
