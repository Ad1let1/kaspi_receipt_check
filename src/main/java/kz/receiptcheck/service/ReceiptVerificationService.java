package kz.receiptcheck.service;

import kz.receiptcheck.exception.ReceiptParseException;
import kz.receiptcheck.parser.ParsedReceipt;
import kz.receiptcheck.parser.PdfReceiptParser;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Entry point for receipt verification. Routes by document type:
 * <ul>
 *   <li>if the PDF contains a Kaspi verification QR/URL it is a <b>fiscal</b> receipt - verified
 *       online against Kaspi ({@link FiscalReceiptVerifier});</li>
 *   <li>otherwise it is treated as an image-only <b>transfer</b> receipt - OCR-extracted and
 *       checked best-effort ({@link TransferReceiptVerifier}).</li>
 * </ul>
 */
@Service
public class ReceiptVerificationService {

    private static final Logger log = LoggerFactory.getLogger(ReceiptVerificationService.class);

    private final PdfReceiptParser pdfReceiptParser;
    private final FiscalReceiptVerifier fiscalReceiptVerifier;
    private final TransferReceiptVerifier transferReceiptVerifier;

    public ReceiptVerificationService(PdfReceiptParser pdfReceiptParser,
                                      FiscalReceiptVerifier fiscalReceiptVerifier,
                                      TransferReceiptVerifier transferReceiptVerifier) {
        this.pdfReceiptParser = pdfReceiptParser;
        this.fiscalReceiptVerifier = fiscalReceiptVerifier;
        this.transferReceiptVerifier = transferReceiptVerifier;
    }

    public VerifyReceiptResponse verify(VerifyReceiptCommand command) {
        ParsedReceipt parsed;
        try {
            parsed = pdfReceiptParser.parse(command.pdfBytes());
        } catch (ReceiptParseException ex) {
            log.debug("No Kaspi QR found, routing to transfer-receipt path: {}", ex.getMessage());
            return transferReceiptVerifier.verify(command.pdfBytes(), command);
        }
        return fiscalReceiptVerifier.verify(parsed, command);
    }
}
