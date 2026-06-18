package kz.receiptcheck.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import kz.receiptcheck.client.exception.KaspiReceiptNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class KaspiReceiptResponseParserTest {

    private final KaspiReceiptResponseParser parser =
            new KaspiReceiptResponseParser(new ObjectMapper());

    @Test
    void parsesJsonResponse() {
        String json = """
                {
                  "amount": 1000.50,
                  "title": "ИП АЛИБЕКОВ",
                  "iinBin": "123456789012",
                  "paymentMethod": "Kaspi Gold"
                }
                """;

        KaspiReceiptData data = parser.parse("QR1", MediaType.APPLICATION_JSON, json);

        assertThat(data.amount()).isEqualByComparingTo("1000.50");
        assertThat(data.sellerName()).isEqualTo("ИП АЛИБЕКОВ");
        assertThat(data.iinBin()).isEqualTo("123456789012");
        assertThat(data.paymentMethod()).isEqualTo("Kaspi Gold");
    }

    @Test
    void parsesNestedJson() {
        String json = """
                { "status": "ok", "receipt": { "sum": "2500", "bin": "987654321098" } }
                """;

        KaspiReceiptData data = parser.parse("QR1", MediaType.APPLICATION_JSON, json);

        assertThat(data.amount()).isEqualByComparingTo("2500");
        assertThat(data.iinBin()).isEqualTo("987654321098");
    }

    @Test
    void parsesHtmlResponse() {
        String html = """
                <html><body>
                  <div>Сумма: 1 000,50 ₸</div>
                  <div>ИИН/БИН продавца: 123456789012</div>
                  <div>Способ оплаты: Kaspi Gold</div>
                </body></html>
                """;

        KaspiReceiptData data = parser.parse("QR1", MediaType.TEXT_HTML, html);

        assertThat(data.amount()).isEqualByComparingTo("1000.50");
        assertThat(data.iinBin()).isEqualTo("123456789012");
        assertThat(data.paymentMethod()).isEqualToIgnoringCase("Kaspi Gold");
    }

    @Test
    void throwsNotFoundWhenAmountMissing() {
        assertThatThrownBy(() -> parser.parse("QR1", MediaType.TEXT_HTML,
                "<html><body>Чек не найден</body></html>"))
                .isInstanceOf(KaspiReceiptNotFoundException.class);
    }

    @Test
    void throwsNotFoundOnEmptyBody() {
        assertThatThrownBy(() -> parser.parse("QR1", MediaType.APPLICATION_JSON, ""))
                .isInstanceOf(KaspiReceiptNotFoundException.class);
    }
}
