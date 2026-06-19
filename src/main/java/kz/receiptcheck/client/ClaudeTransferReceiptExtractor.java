package kz.receiptcheck.client;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.DocumentBlockParam;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import com.anthropic.models.messages.TextBlockParam;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import kz.receiptcheck.client.exception.ReceiptExtractionException;
import kz.receiptcheck.config.ClaudeProperties;
import kz.receiptcheck.parser.KaspiDateTimes;
import kz.receiptcheck.util.Amounts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Extracts transfer-receipt fields using the Claude vision API. The PDF (which is a single
 * flat image with no text layer) is sent as a document block and Claude returns a typed,
 * schema-constrained {@link TransferReceiptExtraction} via structured outputs.
 * Inactive when app.transfer.stub.enabled=true (StubTransferReceiptExtractor is used instead).
 */
@Component
@ConditionalOnProperty(name = "app.transfer.stub.enabled", havingValue = "false", matchIfMissing = true)
public class ClaudeTransferReceiptExtractor implements TransferReceiptExtractor {

    private static final Logger log = LoggerFactory.getLogger(ClaudeTransferReceiptExtractor.class);

    private static final String PROMPT = """
            This PDF is a screenshot-style Kaspi (Kazakhstan) receipt. Extract the fields defined by
            the output schema. The receipt is in Russian/Kazakh. Read the amount near the top
            (large green number with the tenge symbol), the recipient name at the very top, and the
            labelled rows ('Тип перевода', 'No квитанции', 'Дата и время', 'Отправитель', 'Откуда').
            If the document is not a Kaspi transfer or payment receipt, set isTransferReceipt to false.
            Do not invent values: use an empty string for anything you cannot read.""";

    private final AnthropicClient client;
    private final ClaudeProperties properties;

    public ClaudeTransferReceiptExtractor(AnthropicClient client, ClaudeProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    @Override
    public TransferReceiptData extract(byte[] pdfBytes) {
        TransferReceiptExtraction extraction = callClaude(pdfBytes);
        return map(extraction);
    }

    private TransferReceiptExtraction callClaude(byte[] pdfBytes) {
        String base64 = Base64.getEncoder().encodeToString(pdfBytes);
        List<ContentBlockParam> blocks = List.of(
                ContentBlockParam.ofDocument(DocumentBlockParam.builder().base64Source(base64).build()),
                ContentBlockParam.ofText(TextBlockParam.builder().text(PROMPT).build()));

        StructuredMessageCreateParams<TransferReceiptExtraction> params = MessageCreateParams.builder()
                .model(properties.model())
                .maxTokens(properties.maxTokens())
                .addUserMessageOfBlockParams(blocks)
                .outputConfig(TransferReceiptExtraction.class)
                .build();

        try {
            return client.messages().create(params).content().stream()
                    .flatMap(block -> block.text().stream())
                    .map(typed -> typed.text())
                    .findFirst()
                    .orElseThrow(() -> new ReceiptExtractionException(
                            "Claude returned no structured content for the receipt"));
        } catch (ReceiptExtractionException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.warn("Claude extraction call failed: {}", ex.toString());
            throw new ReceiptExtractionException("Claude receipt extraction is unavailable", ex);
        }
    }

    private TransferReceiptData map(TransferReceiptExtraction extraction) {
        BigDecimal amount = Amounts.normalize(extraction.amount());
        LocalDateTime saleDate = KaspiDateTimes.parseTransferDateOrNull(extraction.dateTime());
        String checkNumber = extraction.checkNumber() == null
                ? null
                : extraction.checkNumber().replaceAll("\\s", "");
        return new TransferReceiptData(
                extraction.isTransferReceipt(),
                blankToNull(checkNumber),
                amount,
                blankToNull(extraction.recipientName()),
                blankToNull(extraction.senderName()),
                blankToNull(extraction.source()),
                saleDate);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
