package kz.receiptcheck.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import kz.receiptcheck.client.TransferReceiptData;
import kz.receiptcheck.client.TransferReceiptExtractor;
import kz.receiptcheck.client.exception.ReceiptExtractionException;
import kz.receiptcheck.config.AppRetryProperties;
import kz.receiptcheck.config.AppTransferProperties;
import kz.receiptcheck.service.TransferTamperInspector.TamperInspection;
import kz.receiptcheck.web.dto.VerificationStatus;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransferReceiptVerifierTest {

    @Mock
    private TransferReceiptExtractor extractor;
    @Mock
    private TransferTamperInspector tamperInspector;
    @Mock
    private PaymentRegistrationService registrationService;

    private static final byte[] PDF = {1, 2, 3};
    private static final String CHECK = "854953792243851447";

    private TransferReceiptVerifier verifier(List<String> accountNames, boolean rejectOnTamper) {
        return new TransferReceiptVerifier(extractor, tamperInspector, new ReceiptValidator(),
                registrationService, new AppTransferProperties(accountNames, rejectOnTamper),
                new AppRetryProperties(5));
    }

    private TransferReceiptData data(String recipient) {
        return new TransferReceiptData(true, CHECK, new BigDecimal("2850"), recipient,
                "Серғазыұлы Ә.", "Kaspi Gold", LocalDateTime.now().minusDays(1));
    }

    private VerifyReceiptCommand command() {
        return new VerifyReceiptCommand(PDF, "u1", new BigDecimal("1000"), null, null, true, 14, null);
    }

    @Test
    void reportsTransientExtractionError() {
        when(extractor.extract(PDF)).thenThrow(new ReceiptExtractionException("claude down"));

        VerifyReceiptResponse response = verifier(List.of(), true).verify(PDF, command());

        assertThat(response.status()).isEqualTo(VerificationStatus.TRANSIENT_EXTRACTION_ERROR);
        assertThat(response.retryAfter()).isEqualTo(5);
        verify(registrationService, never()).register(any());
    }

    @Test
    void reportsUnreadableWhenNotTransferReceipt() {
        when(extractor.extract(PDF)).thenReturn(
                new TransferReceiptData(false, null, null, null, null, null, null));

        VerifyReceiptResponse response = verifier(List.of(), true).verify(PDF, command());

        assertThat(response.status()).isEqualTo(VerificationStatus.UNREADABLE_PDF);
        verify(registrationService, never()).register(any());
    }

    @Test
    void rejectsWhenTamperSuspected() {
        when(extractor.extract(PDF)).thenReturn(data("Чамсия Р."));
        when(tamperInspector.inspect(PDF)).thenReturn(new TamperInspection(true, List.of("no image")));

        VerifyReceiptResponse response = verifier(List.of(), true).verify(PDF, command());

        assertThat(response.status()).isEqualTo(VerificationStatus.REJECTED_TAMPER_SUSPECTED);
        verify(registrationService, never()).register(any());
    }

    @Test
    void rejectsRecipientMismatch() {
        when(extractor.extract(PDF)).thenReturn(data("Кто-то Другой"));
        lenient().when(tamperInspector.inspect(PDF)).thenReturn(new TamperInspection(false, List.of()));

        VerifyReceiptResponse response = verifier(List.of("Чамсия Р."), true).verify(PDF, command());

        assertThat(response.status()).isEqualTo(VerificationStatus.REJECTED_RECIPIENT_MISMATCH);
        verify(registrationService, never()).register(any());
    }

    @Test
    void delegatesToRegistrationWhenChecksPass() {
        when(extractor.extract(PDF)).thenReturn(data("Чамсия Р."));
        when(tamperInspector.inspect(PDF)).thenReturn(new TamperInspection(false, List.of()));
        VerifyReceiptResponse expected = VerifyReceiptResponse.builder(VerificationStatus.VALID).build();
        when(registrationService.register(any())).thenReturn(expected);

        VerifyReceiptResponse response = verifier(List.of("Чамсия Р."), true).verify(PDF, command());

        assertThat(response).isSameAs(expected);
        verify(registrationService).register(any(RegistrationCommand.class));
    }

    @Test
    void skipsTamperCheckWhenDisabled() {
        when(extractor.extract(PDF)).thenReturn(data("Чамсия Р."));
        VerifyReceiptResponse expected = VerifyReceiptResponse.builder(VerificationStatus.VALID).build();
        when(registrationService.register(any())).thenReturn(expected);

        VerifyReceiptResponse response = verifier(List.of(), false).verify(PDF, command());

        assertThat(response).isSameAs(expected);
        verify(tamperInspector, never()).inspect(any());
    }
}
