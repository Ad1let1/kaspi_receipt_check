package kz.receiptcheck.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import kz.receiptcheck.client.KaspiReceiptClient;
import kz.receiptcheck.client.KaspiReceiptData;
import kz.receiptcheck.client.exception.KaspiReceiptNotFoundException;
import kz.receiptcheck.client.exception.KaspiTransientException;
import kz.receiptcheck.config.AppRetryProperties;
import kz.receiptcheck.exception.ReceiptParseException;
import kz.receiptcheck.parser.ParsedReceipt;
import kz.receiptcheck.parser.PdfReceiptParser;
import kz.receiptcheck.web.dto.VerificationStatus;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReceiptVerificationServiceTest {

    @Mock
    private PdfReceiptParser pdfReceiptParser;
    @Mock
    private KaspiReceiptClient kaspiReceiptClient;
    @Mock
    private PaymentRegistrationService registrationService;

    private ReceiptVerificationService service;

    private static final String CHECK = "KKM1";

    @BeforeEach
    void setUp() {
        service = new ReceiptVerificationService(pdfReceiptParser, kaspiReceiptClient,
                registrationService, new AppRetryProperties(5));
    }

    private VerifyReceiptCommand command(String iin, String sellerName) {
        return new VerifyReceiptCommand(new byte[]{1}, "u1", new BigDecimal("1000"), iin, sellerName, true, 14, null);
    }

    private ParsedReceipt parsed(BigDecimal pdfAmount) {
        return new ParsedReceipt(CHECK, "/web?extTranId=" + CHECK,
                LocalDateTime.now().minusDays(1), pdfAmount);
    }

    private KaspiReceiptData kaspi(BigDecimal amount, String iin, String seller) {
        return new KaspiReceiptData(CHECK, amount, seller, iin, "Kaspi Gold", null);
    }

    @Test
    void returnsUnreadableWhenNoQr() {
        when(pdfReceiptParser.parse(any())).thenThrow(new ReceiptParseException("no QR"));

        VerifyReceiptResponse response = service.verify(command(null, null));

        assertThat(response.status()).isEqualTo(VerificationStatus.UNREADABLE_PDF);
        verifyNoInteractions(kaspiReceiptClient, registrationService);
    }

    @Test
    void reportsTransientKaspiError() {
        when(pdfReceiptParser.parse(any())).thenReturn(parsed(null));
        when(kaspiReceiptClient.fetch(eq(CHECK), any())).thenThrow(new KaspiTransientException("down"));

        VerifyReceiptResponse response = service.verify(command(null, null));

        assertThat(response.status()).isEqualTo(VerificationStatus.TRANSIENT_KASPI_ERROR);
        assertThat(response.retryAfter()).isEqualTo(5);
        verifyNoInteractions(registrationService);
    }

    @Test
    void reportsReceiptNotFound() {
        when(pdfReceiptParser.parse(any())).thenReturn(parsed(null));
        when(kaspiReceiptClient.fetch(eq(CHECK), any())).thenThrow(new KaspiReceiptNotFoundException(CHECK));

        VerifyReceiptResponse response = service.verify(command(null, null));

        assertThat(response.status()).isEqualTo(VerificationStatus.RECEIPT_NOT_FOUND);
        verifyNoInteractions(registrationService);
    }

    @Test
    void rejectsAmountMismatch() {
        when(pdfReceiptParser.parse(any())).thenReturn(parsed(new BigDecimal("999")));
        when(kaspiReceiptClient.fetch(eq(CHECK), any()))
                .thenReturn(kaspi(new BigDecimal("1000"), null, "ИП АЛИБЕКОВ"));

        VerifyReceiptResponse response = service.verify(command(null, null));

        assertThat(response.status()).isEqualTo(VerificationStatus.REJECTED_AMOUNT_MISMATCH);
        verifyNoInteractions(registrationService);
    }

    @Test
    void rejectsIinMismatch() {
        when(pdfReceiptParser.parse(any())).thenReturn(parsed(null));
        when(kaspiReceiptClient.fetch(eq(CHECK), any()))
                .thenReturn(kaspi(new BigDecimal("1000"), "999999999999", "ИП АЛИБЕКОВ"));

        VerifyReceiptResponse response = service.verify(command("123456789012", null));

        assertThat(response.status()).isEqualTo(VerificationStatus.REJECTED_IIN_MISMATCH);
        verifyNoInteractions(registrationService);
    }

    @Test
    void rejectsIinWhenKaspiHasNone() {
        when(pdfReceiptParser.parse(any())).thenReturn(parsed(null));
        when(kaspiReceiptClient.fetch(eq(CHECK), any()))
                .thenReturn(kaspi(new BigDecimal("1000"), null, "ИП АЛИБЕКОВ"));

        // IIN requested but Kaspi didn't return one → reject
        VerifyReceiptResponse response = service.verify(command("123456789012", "ИП АЛИБЕКОВ"));

        assertThat(response.status()).isEqualTo(VerificationStatus.REJECTED_IIN_MISMATCH);
        verifyNoInteractions(registrationService);
    }

    @Test
    void rejectsSellerMismatch() {
        when(pdfReceiptParser.parse(any())).thenReturn(parsed(null));
        when(kaspiReceiptClient.fetch(eq(CHECK), any()))
                .thenReturn(kaspi(new BigDecimal("1000"), null, "ИП АЛИБЕКОВ"));

        VerifyReceiptResponse response = service.verify(command(null, "ТОО РОГА"));

        assertThat(response.status()).isEqualTo(VerificationStatus.REJECTED_SELLER_MISMATCH);
        verifyNoInteractions(registrationService);
    }

    @Test
    void sellerNameMatchIsCaseInsensitive() {
        when(pdfReceiptParser.parse(any())).thenReturn(parsed(null));
        when(kaspiReceiptClient.fetch(eq(CHECK), any()))
                .thenReturn(kaspi(new BigDecimal("1000"), null, "ИП АЛИБЕКОВ"));
        VerifyReceiptResponse expected = VerifyReceiptResponse.builder(VerificationStatus.VALID).build();
        when(registrationService.register(any())).thenReturn(expected);

        VerifyReceiptResponse response = service.verify(command(null, "ип алибеков"));

        assertThat(response.status()).isEqualTo(VerificationStatus.VALID);
    }

    @Test
    void noSellerCriteriaPassesWithoutCheck() {
        when(pdfReceiptParser.parse(any())).thenReturn(parsed(null));
        when(kaspiReceiptClient.fetch(eq(CHECK), any()))
                .thenReturn(kaspi(new BigDecimal("1000"), null, null));
        VerifyReceiptResponse expected = VerifyReceiptResponse.builder(VerificationStatus.VALID).build();
        when(registrationService.register(any())).thenReturn(expected);

        VerifyReceiptResponse response = service.verify(command(null, null));

        assertThat(response).isSameAs(expected);
        verify(registrationService).register(any(RegistrationCommand.class));
    }

    @Test
    void delegatesToRegistrationWhenChecksPass() {
        when(pdfReceiptParser.parse(any())).thenReturn(parsed(null));
        when(kaspiReceiptClient.fetch(eq(CHECK), any()))
                .thenReturn(kaspi(new BigDecimal("1000"), "123456789012", "ИП АЛИБЕКОВ"));
        VerifyReceiptResponse expected = VerifyReceiptResponse.builder(VerificationStatus.VALID).build();
        when(registrationService.register(any())).thenReturn(expected);

        VerifyReceiptResponse response = service.verify(command("123456789012", null));

        assertThat(response).isSameAs(expected);
        verify(registrationService).register(any(RegistrationCommand.class));
    }
}
