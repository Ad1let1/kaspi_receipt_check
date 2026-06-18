package kz.receiptcheck.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Duration;
import kz.receiptcheck.client.exception.KaspiReceiptNotFoundException;
import kz.receiptcheck.client.exception.KaspiTransientException;
import kz.receiptcheck.config.KaspiClientProperties;
import kz.receiptcheck.config.WebClientConfig;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

class KaspiReceiptClientImplTest {

    private MockWebServer server;
    private KaspiReceiptClientImpl client;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();

        String baseUrl = server.url("/").toString().replaceAll("/$", "");
        KaspiClientProperties properties = new KaspiClientProperties(
                baseUrl, Duration.ofSeconds(2), Duration.ofMillis(500), 1, Duration.ofMillis(50));
        WebClient webClient = new WebClientConfig().kaspiWebClient(properties);
        KaspiReceiptResponseParser parser = new KaspiReceiptResponseParser(new ObjectMapper());
        client = new KaspiReceiptClientImpl(webClient, parser, properties);
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    void fetchesAndParsesSuccessfulResponse() throws InterruptedException {
        server.enqueue(new MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("{\"amount\":1000.50,\"title\":\"ИП АЛИБЕКОВ\",\"iinBin\":\"123456789012\"}"));

        KaspiReceiptData data = client.fetch("KKM1", "2024-04-02 19:19:38");

        assertThat(data.amount()).isEqualByComparingTo("1000.50");
        assertThat(data.iinBin()).isEqualTo("123456789012");
        RecordedRequest request = server.takeRequest();
        assertThat(request.getPath()).contains("/web?extTranId=KKM1");
        assertThat(request.getPath()).contains("sale_date=");
    }

    @Test
    void retriesOnceOnServerErrorThenSucceeds() {
        server.enqueue(new MockResponse().setResponseCode(503));
        server.enqueue(new MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("{\"amount\":500}"));

        KaspiReceiptData data = client.fetch("KKM1", "2024-04-02 19:19:38");

        assertThat(data.amount()).isEqualByComparingTo("500");
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void throwsTransientOnPersistentServerError() {
        server.enqueue(new MockResponse().setResponseCode(500));
        server.enqueue(new MockResponse().setResponseCode(500));

        assertThatThrownBy(() -> client.fetch("KKM1", "2024-04-02 19:19:38"))
                .isInstanceOf(KaspiTransientException.class);
    }

    @Test
    void throwsNotFoundOnClientError() {
        server.enqueue(new MockResponse().setResponseCode(404));

        assertThatThrownBy(() -> client.fetch("KKM1", "2024-04-02 19:19:38"))
                .isInstanceOf(KaspiReceiptNotFoundException.class);
    }

    @Test
    void throwsTransientOnTimeout() {
        server.enqueue(new MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("{\"amount\":500}")
                .setBodyDelay(2, java.util.concurrent.TimeUnit.SECONDS));

        assertThatThrownBy(() -> client.fetch("KKM1", "2024-04-02 19:19:38"))
                .isInstanceOf(KaspiTransientException.class);
    }
}
