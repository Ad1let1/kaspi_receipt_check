package kz.receiptcheck.client;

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
 * Calls Kaspi's {@code /web?extTranId=...&sale_date=...} verification endpoint.
 *
 * <p>Error semantics mirror the reference service:
 * <ul>
 *   <li>a fast HTTP 5xx is retried once (configurable) after a short delay;</li>
 *   <li>a 4xx (incl. 404) means the receipt is unknown to Kaspi - permanent rejection;</li>
 *   <li>repeated 5xx / timeout / network error is reported as a retry-safe transient failure.</li>
 * </ul>
 */
@Component
public class KaspiReceiptClientImpl implements KaspiReceiptClient {

    private static final Logger log = LoggerFactory.getLogger(KaspiReceiptClientImpl.class);

    private final WebClient webClient;
    private final KaspiReceiptResponseParser responseParser;
    private final Retry retrySpec;

    public KaspiReceiptClientImpl(WebClient kaspiWebClient,
                                  KaspiReceiptResponseParser responseParser,
                                  KaspiClientProperties properties) {
        this.webClient = kaspiWebClient;
        this.responseParser = responseParser;
        this.retrySpec = Retry.fixedDelay(properties.retryAttempts(), properties.retryDelay())
                .filter(KaspiReceiptClientImpl::isRetryableServerError)
                .onRetryExhaustedThrow((spec, signal) -> signal.failure());
    }

    @Override
    public KaspiReceiptData fetch(String extTranId, String rawSaleDate) {
        Mono<RawResponse> request = webClient.get()
                .uri(builder -> builder.path("/web")
                        .queryParam("extTranId", extTranId)
                        .queryParam("sale_date", rawSaleDate)
                        .build())
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_HTML)
                .exchangeToMono(response -> {
                    HttpStatusCode status = response.statusCode();
                    if (status.is5xxServerError()) {
                        // Surface as a WebClientResponseException so the retry filter can act.
                        return response.createException().flatMap(Mono::error);
                    }
                    if (status.is4xxClientError()) {
                        return response.releaseBody()
                                .then(Mono.error(new KaspiReceiptNotFoundException(extTranId)));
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
            log.warn("Transient failure calling Kaspi for {}: {}", extTranId, ex.toString());
            throw new KaspiTransientException("Kaspi receipt service is unavailable", ex);
        }
        if (raw == null) {
            throw new KaspiTransientException("Empty response from Kaspi receipt service");
        }
        return responseParser.parse(extTranId, raw.contentType(), raw.body());
    }

    private static boolean isRetryableServerError(Throwable throwable) {
        return throwable instanceof WebClientResponseException ex && ex.getStatusCode().is5xxServerError();
    }

    private record RawResponse(MediaType contentType, String body) {
    }
}
