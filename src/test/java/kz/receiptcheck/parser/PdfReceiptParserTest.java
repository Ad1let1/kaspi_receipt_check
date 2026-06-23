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
    void extractsCheckNumberAndPathFromTextLayer() throws Exception {
        byte[] pdf = TestPdfFactory.withTextUrl(URL, "Receipt total: 1000.50 KZT");

        ParsedReceipt result = parser.parse(pdf);

        assertThat(result.checkNumber()).isEqualTo("KKM2031681");
        assertThat(result.kaspiPath()).startsWith("/web?extTranId=KKM2031681");
        assertThat(result.kaspiPath()).contains("sale_date=");
        assertThat(result.saleDateTime()).isNotNull();
        assertThat(result.saleDateTime().getYear()).isEqualTo(2024);
    }

    @Test
    void extractsCheckNumberFromQrCode() throws Exception {
        byte[] pdf = TestPdfFactory.withQrCode(URL);

        ParsedReceipt result = parser.parse(pdf);

        assertThat(result.checkNumber()).isEqualTo("KKM2031681");
        assertThat(result.kaspiPath()).startsWith("/web?extTranId=KKM2031681");
    }

    @Test
    void extractsCheckNumberFromNewFiscalUrlFormat() throws Exception {
        String newUrl = "https://receipt.kaspi.kz/web/fiscal?i=728391554507&f=600704526932&s=10.0&t=2026-06-22%2014%3A17%3A36.938853";
        byte[] pdf = TestPdfFactory.withQrCode(newUrl);

        ParsedReceipt result = parser.parse(pdf);

        assertThat(result.checkNumber()).isEqualTo("728391554507");
        assertThat(result.kaspiPath()).startsWith("/web/fiscal?i=728391554507");
        assertThat(result.saleDateTime()).isNotNull();
        assertThat(result.saleDateTime().getYear()).isEqualTo(2026);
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
