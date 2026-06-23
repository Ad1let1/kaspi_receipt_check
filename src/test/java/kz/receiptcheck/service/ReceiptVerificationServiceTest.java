package kz.receiptcheck.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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
    private FiscalReceiptVerifier fiscalReceiptVerifier;

    private ReceiptVerificationService service;

    private final VerifyReceiptCommand command =
            new VerifyReceiptCommand(new byte[]{1}, "u1", new BigDecimal("1000"), null, null, true, 14, null);

    @BeforeEach
    void setUp() {
        service = new ReceiptVerificationService(pdfReceiptParser, fiscalReceiptVerifier);
    }

    @Test
    void routesToFiscalWhenQrPresent() {
        ParsedReceipt parsed = new ParsedReceipt("KKM1", "2024-04-02 19:19:38",
                LocalDateTime.now().minusDays(1), null);
        when(pdfReceiptParser.parse(any())).thenReturn(parsed);
        VerifyReceiptResponse expected = VerifyReceiptResponse.builder(VerificationStatus.VALID).build();
        when(fiscalReceiptVerifier.verify(eq(parsed), eq(command))).thenReturn(expected);

        VerifyReceiptResponse response = service.verify(command);

        assertThat(response).isSameAs(expected);
    }

    @Test
    void returnsUnreadableWhenNoQr() {
        when(pdfReceiptParser.parse(any())).thenThrow(new ReceiptParseException("no QR"));

        VerifyReceiptResponse response = service.verify(command);

        assertThat(response.status()).isEqualTo(VerificationStatus.UNREADABLE_PDF);
        verify(fiscalReceiptVerifier, never()).verify(any(), any());
    }
}
