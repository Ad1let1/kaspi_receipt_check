package kz.receiptcheck.service;

import kz.receiptcheck.exception.ReceiptParseException;
import kz.receiptcheck.parser.ParsedReceipt;
import kz.receiptcheck.parser.PdfReceiptParser;
import kz.receiptcheck.web.dto.VerificationStatus;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ReceiptVerificationService {

    private static final Logger log = LoggerFactory.getLogger(ReceiptVerificationService.class);

    private final PdfReceiptParser pdfReceiptParser;
    private final FiscalReceiptVerifier fiscalReceiptVerifier;

    public ReceiptVerificationService(PdfReceiptParser pdfReceiptParser,
                                      FiscalReceiptVerifier fiscalReceiptVerifier) {
        this.pdfReceiptParser = pdfReceiptParser;
        this.fiscalReceiptVerifier = fiscalReceiptVerifier;
    }

    public VerifyReceiptResponse verify(VerifyReceiptCommand command) {
        ParsedReceipt parsed;
        try {
            parsed = pdfReceiptParser.parse(command.pdfBytes());
        } catch (ReceiptParseException ex) {
            log.debug("No Kaspi QR found in uploaded PDF: {}", ex.getMessage());
            return VerifyReceiptResponse.builder(VerificationStatus.UNREADABLE_PDF).build();
        }
        return fiscalReceiptVerifier.verify(parsed, command);
    }
}
