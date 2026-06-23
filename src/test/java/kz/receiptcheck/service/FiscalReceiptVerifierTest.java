package kz.receiptcheck.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import kz.receiptcheck.client.KaspiReceiptClient;
import kz.receiptcheck.client.KaspiReceiptData;
import kz.receiptcheck.client.exception.KaspiReceiptNotFoundException;
import kz.receiptcheck.client.exception.KaspiTransientException;
import kz.receiptcheck.config.AppRetryProperties;
import kz.receiptcheck.parser.ParsedReceipt;
import kz.receiptcheck.web.dto.VerificationStatus;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FiscalReceiptVerifierTest {

    @Mock
    private KaspiReceiptClient kaspiReceiptClient;
    @Mock
    private PaymentRegistrationService registrationService;

    private FiscalReceiptVerifier verifier;

    private static final String CHECK = "KKM1";

    @BeforeEach
    void setUp() {
        verifier = new FiscalReceiptVerifier(kaspiReceiptClient, new ReceiptValidator(),
                registrationService, new AppRetryProperties(5));
    }

    private ParsedReceipt parsed(BigDecimal pdfAmount) {
        return new ParsedReceipt(CHECK, "/web?extTranId=" + CHECK + "&sale_date=2024-04-02+19%3A19%3A38",
                LocalDateTime.now().minusDays(1), pdfAmount);
    }

    private KaspiReceiptData kaspi(BigDecimal amount, String iin) {
        return new KaspiReceiptData(CHECK, amount, "ИП АЛИБЕКОВ", iin, "Kaspi Gold", null);
    }

    private VerifyReceiptCommand command(String iin) {
        return new VerifyReceiptCommand(new byte[]{1}, "u1", new BigDecimal("1000"), iin, null, true, 14, null);
    }

    @Test
    void reportsTransientKaspiError() {
        when(kaspiReceiptClient.fetch(eq(CHECK), any())).thenThrow(new KaspiTransientException("down"));

        VerifyReceiptResponse response = verifier.verify(parsed(null), command(null));

        assertThat(response.status()).isEqualTo(VerificationStatus.TRANSIENT_KASPI_ERROR);
        assertThat(response.retryAfter()).isEqualTo(5);
        verify(registrationService, never()).register(any());
    }

    @Test
    void reportsReceiptNotFound() {
        when(kaspiReceiptClient.fetch(eq(CHECK), any())).thenThrow(new KaspiReceiptNotFoundException(CHECK));

        VerifyReceiptResponse response = verifier.verify(parsed(null), command(null));

        assertThat(response.status()).isEqualTo(VerificationStatus.RECEIPT_NOT_FOUND);
        verify(registrationService, never()).register(any());
    }

    @Test
    void rejectsAmountMismatch() {
        when(kaspiReceiptClient.fetch(eq(CHECK), any())).thenReturn(kaspi(new BigDecimal("1000"), "123456789012"));

        VerifyReceiptResponse response = verifier.verify(parsed(new BigDecimal("999")), command(null));

        assertThat(response.status()).isEqualTo(VerificationStatus.REJECTED_AMOUNT_MISMATCH);
        verify(registrationService, never()).register(any());
    }

    @Test
    void rejectsIinMismatch() {
        when(kaspiReceiptClient.fetch(eq(CHECK), any())).thenReturn(kaspi(new BigDecimal("1000"), "999999999999"));

        VerifyReceiptResponse response = verifier.verify(parsed(null), command("123456789012"));

        assertThat(response.status()).isEqualTo(VerificationStatus.REJECTED_IIN_MISMATCH);
        verify(registrationService, never()).register(any());
    }

    @Test
    void delegatesToRegistrationWhenChecksPass() {
        when(kaspiReceiptClient.fetch(eq(CHECK), any())).thenReturn(kaspi(new BigDecimal("1000"), "123456789012"));
        VerifyReceiptResponse expected = VerifyReceiptResponse.builder(VerificationStatus.VALID).build();
        when(registrationService.register(any())).thenReturn(expected);

        VerifyReceiptResponse response = verifier.verify(parsed(null), command("123456789012"));

        assertThat(response).isSameAs(expected);
        verify(registrationService).register(any(RegistrationCommand.class));
    }
}
