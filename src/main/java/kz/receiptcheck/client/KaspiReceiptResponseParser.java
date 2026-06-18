package kz.receiptcheck.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import kz.receiptcheck.client.exception.KaspiReceiptNotFoundException;
import kz.receiptcheck.util.Amounts;
import org.jsoup.Jsoup;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

/**
 * Parses Kaspi's verification response into a {@link KaspiReceiptData}.
 *
 * <p><b>Calibration note:</b> {@code receipt.kaspi.kz} is undocumented and may return JSON
 * or an HTML page. Both are handled here; the field names / regexes below are the calibration
 * points to confirm against a real receipt. The amount is mandatory - if it cannot be found,
 * the receipt is treated as not present.
 */
@Component
public class KaspiReceiptResponseParser {

    private static final Logger log = LoggerFactory.getLogger(KaspiReceiptResponseParser.class);

    // Candidate JSON field names (compared case-insensitively).
    private static final Set<String> AMOUNT_KEYS = Set.of("amount", "sum", "summa", "total");
    private static final Set<String> SELLER_KEYS =
            Set.of("title", "sellername", "seller_name", "merchantname", "shopname", "name");
    private static final Set<String> IIN_KEYS = Set.of("iinbin", "iin_bin", "iin", "bin");
    private static final Set<String> METHOD_KEYS =
            Set.of("paymentmethod", "payment_method", "method", "paymenttype");

    // HTML/text fallbacks.
    private static final Pattern HTML_AMOUNT = Pattern.compile("([0-9][0-9.,\\s\\u00A0]*)\\s*₸");
    private static final Pattern HTML_IIN = Pattern.compile("\\b(\\d{12})\\b");
    private static final Pattern HTML_METHOD =
            Pattern.compile("Kaspi\\s+(?:Gold|Red|Pay|QR)", Pattern.CASE_INSENSITIVE);

    private final ObjectMapper objectMapper;

    public KaspiReceiptResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public KaspiReceiptData parse(String checkNumber, MediaType contentType, String body) {
        if (body == null || body.isBlank()) {
            throw new KaspiReceiptNotFoundException(checkNumber);
        }
        boolean looksJson = (contentType != null && contentType.includes(MediaType.APPLICATION_JSON))
                || body.stripLeading().startsWith("{");
        KaspiReceiptData data = looksJson ? parseJson(checkNumber, body) : parseHtml(checkNumber, body);
        if (data.amount() == null) {
            log.warn("Kaspi response for {} did not contain a parseable amount", checkNumber);
            throw new KaspiReceiptNotFoundException(checkNumber);
        }
        return data;
    }

    private KaspiReceiptData parseJson(String checkNumber, String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            BigDecimal amount = Amounts.normalize(findValue(root, AMOUNT_KEYS));
            String seller = findValue(root, SELLER_KEYS);
            String iin = findValue(root, IIN_KEYS);
            String method = findValue(root, METHOD_KEYS);
            return new KaspiReceiptData(checkNumber, amount, seller, iin, method, null);
        } catch (KaspiReceiptNotFoundException ex) {
            throw ex;
        } catch (Exception ex) {
            // Body claimed to be JSON but was not parseable - fall back to text scraping.
            log.debug("JSON parse failed for {}, falling back to HTML: {}", checkNumber, ex.getMessage());
            return parseHtml(checkNumber, body);
        }
    }

    private KaspiReceiptData parseHtml(String checkNumber, String body) {
        String text = Jsoup.parse(body).text();
        BigDecimal amount = firstMatch(HTML_AMOUNT, text).map(Amounts::normalize).orElse(null);
        String iin = firstMatch(HTML_IIN, text).orElse(null);
        String method = firstWholeMatch(HTML_METHOD, text).orElse(null);
        // Seller name has no reliable label in plain text; left null for HTML responses
        // until calibrated against a real page (IIN-based validation does not need it).
        return new KaspiReceiptData(checkNumber, amount, null, iin, method, null);
    }

    /** Recursively finds the first field whose (lower-cased) name is in {@code keys}. */
    private String findValue(JsonNode node, Set<String> keys) {
        if (node == null) {
            return null;
        }
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                JsonNode value = entry.getValue();
                if (keys.contains(entry.getKey().toLowerCase()) && value.isValueNode()) {
                    return value.asText();
                }
            }
            // Recurse into nested objects only after checking direct fields.
            fields = node.fields();
            while (fields.hasNext()) {
                String found = findValue(fields.next().getValue(), keys);
                if (found != null) {
                    return found;
                }
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                String found = findValue(child, keys);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private java.util.Optional<String> firstMatch(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? java.util.Optional.of(matcher.group(1)) : java.util.Optional.empty();
    }

    private java.util.Optional<String> firstWholeMatch(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? java.util.Optional.of(matcher.group()) : java.util.Optional.empty();
    }
}
