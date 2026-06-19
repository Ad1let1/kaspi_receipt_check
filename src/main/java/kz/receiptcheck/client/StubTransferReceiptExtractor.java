package kz.receiptcheck.client;

import java.time.LocalDateTime;
import kz.receiptcheck.config.AppTransferStubProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Stub extractor for local development and testing. Returns configurable hardcoded data
 * so the full transfer-receipt verification flow can be exercised without a Claude API key.
 * Activated by setting app.transfer.stub.enabled=true.
 */
@Component
@ConditionalOnProperty(name = "app.transfer.stub.enabled", havingValue = "true")
public class StubTransferReceiptExtractor implements TransferReceiptExtractor {

    private static final Logger log = LoggerFactory.getLogger(StubTransferReceiptExtractor.class);

    private final AppTransferStubProperties props;

    public StubTransferReceiptExtractor(AppTransferStubProperties props) {
        this.props = props;
    }

    @Override
    public TransferReceiptData extract(byte[] pdfBytes) {
        log.info("Stub extractor returning hardcoded transfer data (check={})", props.checkNumber());
        return new TransferReceiptData(
                true,
                props.checkNumber(),
                props.amount(),
                props.recipientName(),
                props.senderName(),
                "Kaspi Gold",
                LocalDateTime.now());
    }
}
