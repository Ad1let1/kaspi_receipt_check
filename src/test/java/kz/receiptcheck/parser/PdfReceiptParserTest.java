package kz.receiptcheck.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import kz.receiptcheck.exception.ReceiptParseException;
import kz.receiptcheck.support.TestPdfFactory;
import org.junit.jupiter.api.Test;

class PdfReceiptParserTest {

    private static final String URL =
            "https://receipt.kaspi.kz/web?extTranId=KKM2031681&sale_date=2024-04-02+19:19:38.061000";

    private final PdfReceiptParser parser = new PdfReceiptParser();

    @Test
    void extractsExtTranIdAndSaleDateFromTextLayer() throws Exception {
        // Standard-14 fonts cannot render Cyrillic/tenge glyphs, so the synthetic PDF uses
        // ASCII only. The PDF amount cross-check (which keys on the tenge symbol) is covered
        // separately in ReceiptValidatorTest / ReceiptVerificationServiceTest.
        byte[] pdf = TestPdfFactory.withTextUrl(URL, "Receipt total: 1000.50 KZT");

        ParsedReceipt result = parser.parse(pdf);

        assertThat(result.extTranId()).isEqualTo("KKM2031681");
        assertThat(result.rawSaleDate()).isEqualTo("2024-04-02 19:19:38.061000");
        assertThat(result.saleDateTime()).isNotNull();
        assertThat(result.saleDateTime().getYear()).isEqualTo(2024);
    }

    @Test
    void extractsExtTranIdFromQrCode() throws Exception {
        byte[] pdf = TestPdfFactory.withQrCode(URL);

        ParsedReceipt result = parser.parse(pdf);

        assertThat(result.extTranId()).isEqualTo("KKM2031681");
        assertThat(result.rawSaleDate()).isEqualTo("2024-04-02 19:19:38.061000");
    }

    @Test
    void throwsWhenNoKaspiUrlPresent() throws Exception {
        byte[] pdf = TestPdfFactory.withTextUrl("https://example.com/not-a-receipt", "no amount here");

        assertThatThrownBy(() -> parser.parse(pdf))
                .isInstanceOf(ReceiptParseException.class);
    }

    @Test
    void throwsOnMalformedPdf() {
        assertThatThrownBy(() -> parser.parse("not a pdf at all".getBytes()))
                .isInstanceOf(ReceiptParseException.class);
    }

    @Test
    void throwsOnEmptyInput() {
        assertThatThrownBy(() -> parser.parse(new byte[0]))
                .isInstanceOf(ReceiptParseException.class);
    }
}
