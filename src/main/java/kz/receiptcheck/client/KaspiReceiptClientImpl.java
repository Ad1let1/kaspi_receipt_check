package kz.receiptcheck.client;

import java.net.URI;
import kz.receiptcheck.client.exception.KaspiReceiptNotFoundException;
import kz.receiptcheck.client.exception.KaspiTransientException;
import kz.receiptcheck.config.KaspiClientProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

/**
 * Calls Kaspi's receipt verification endpoint using the path extracted from the QR code.
 *
 * <p>Error semantics:
 * <ul>
 *   <li>a fast HTTP 5xx is retried once (configurable) after a short delay;</li>
 *   <li>a 4xx (incl. 404) means the receipt is unknown to Kaspi — permanent rejection;</li>
 *   <li>repeated 5xx / timeout / network error is reported as a retry-safe transient failure.</li>
 * </ul>
 */
@Component
public class KaspiReceiptClientImpl implements KaspiReceiptClient {

    private static final Logger log = LoggerFactory.getLogger(KaspiReceiptClientImpl.class);

    private final WebClient webClient;
    private final KaspiReceiptResponseParser responseParser;
    private final Retry retrySpec;
    private final String baseUrl;

    public KaspiReceiptClientImpl(WebClient kaspiWebClient,
                                  KaspiReceiptResponseParser responseParser,
                                  KaspiClientProperties properties) {
        this.webClient = kaspiWebClient;
        this.responseParser = responseParser;
        this.baseUrl = properties.baseUrl();
        this.retrySpec = Retry.fixedDelay(properties.retryAttempts(), properties.retryDelay())
                .filter(KaspiReceiptClientImpl::isRetryableServerError)
                .onRetryExhaustedThrow((spec, signal) -> signal.failure());
    }

    @Override
    public KaspiReceiptData fetch(String checkNumber, String kaspiPath) {
        URI uri;
        try {
            uri = URI.create(baseUrl + kaspiPath);
        } catch (IllegalArgumentException ex) {
            log.warn("Malformed kaspiPath for {}: {}", checkNumber, kaspiPath);
            throw new KaspiReceiptNotFoundException(checkNumber);
        }
        Mono<RawResponse> request = webClient.get()
                .uri(uri)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_HTML)
                .exchangeToMono(response -> {
                    HttpStatusCode status = response.statusCode();
                    if (status.is5xxServerError()) {
                        return response.createException().flatMap(Mono::error);
                    }
                    if (status.is4xxClientError()) {
                        return response.releaseBody()
                                .then(Mono.error(new KaspiReceiptNotFoundException(checkNumber)));
                    }
                    MediaType contentType = response.headers().contentType().orElse(MediaType.TEXT_HTML);
                    return response.bodyToMono(String.class)
                            .defaultIfEmpty("")
                            .map(body -> new RawResponse(contentType, body));
                })
                .retryWhen(retrySpec);

        RawResponse raw;
        try {
            raw = request.block();
        } catch (KaspiReceiptNotFoundException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Transient failure calling Kaspi for {}: {}", checkNumber, ex.toString());
            throw new KaspiTransientException("Kaspi receipt service is unavailable", ex);
        }
        if (raw == null) {
            throw new KaspiTransientException("Empty response from Kaspi receipt service");
        }
        return responseParser.parse(checkNumber, raw.contentType(), raw.body());
    }

    private static boolean isRetryableServerError(Throwable throwable) {
        return throwable instanceof WebClientResponseException ex && ex.getStatusCode().is5xxServerError();
    }

    private record RawResponse(MediaType contentType, String body) {
    }
}
