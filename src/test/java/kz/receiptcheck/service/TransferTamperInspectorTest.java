package kz.receiptcheck.service;

import static org.assertj.core.api.Assertions.assertThat;

import kz.receiptcheck.service.TransferTamperInspector.TamperInspection;
import kz.receiptcheck.support.TestPdfFactory;
import org.junit.jupiter.api.Test;

class TransferTamperInspectorTest {

    private final TransferTamperInspector inspector = new TransferTamperInspector();

    @Test
    void cleanKaspiLikeReceiptIsNotSuspicious() throws Exception {
        byte[] pdf = TestPdfFactory.imageOnlyWithProducer("Kaspi.kz");

        TamperInspection result = inspector.inspect(pdf);

        assertThat(result.suspicious()).isFalse();
        assertThat(result.reasons()).isEmpty();
    }

    @Test
    void nonKaspiProducerIsFlagged() throws Exception {
        byte[] pdf = TestPdfFactory.imageOnlyWithProducer("iLovePDF");

        TamperInspection result = inspector.inspect(pdf);

        assertThat(result.suspicious()).isTrue();
        assertThat(result.reasons()).anyMatch(r -> r.contains("producer"));
    }

    @Test
    void textOnlyDocumentWithoutImageIsFlagged() throws Exception {
        byte[] pdf = TestPdfFactory.withTextUrl("https://receipt.kaspi.kz/web?extTranId=X", "some text content here");

        TamperInspection result = inspector.inspect(pdf);

        assertThat(result.suspicious()).isTrue();
        assertThat(result.reasons()).anyMatch(r -> r.contains("no embedded image"));
    }

    @Test
    void malformedPdfIsFlagged() {
        TamperInspection result = inspector.inspect("not a pdf".getBytes());

        assertThat(result.suspicious()).isTrue();
    }
}
