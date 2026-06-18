package kz.receiptcheck.service;

import java.util.Optional;
import kz.receiptcheck.client.TransferReceiptData;
import kz.receiptcheck.client.TransferReceiptExtractor;
import kz.receiptcheck.client.exception.ReceiptExtractionException;
import kz.receiptcheck.config.AppRetryProperties;
import kz.receiptcheck.config.AppTransferProperties;
import kz.receiptcheck.web.dto.VerificationStatus;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Verifies an image-only Kaspi P2P transfer receipt. These have no QR code and no online Kaspi
 * lookup, so verification is best-effort: OCR-extract the fields via Claude, run tamper heuristics,
 * confirm the recipient is our account, then register (dedupe / age / amount / balance).
 */
@Service
public class TransferReceiptVerifier {

    private static final Logger log = LoggerFactory.getLogger(TransferReceiptVerifier.class);

    private final TransferReceiptExtractor extractor;
    private final TransferTamperInspector tamperInspector;
    private final ReceiptValidator validator;
    private final PaymentRegistrationService registrationService;
    private final AppTransferProperties transferProperties;
    private final int retryAfterSeconds;

    public TransferReceiptVerifier(TransferReceiptExtractor extractor,
                                   TransferTamperInspector tamperInspector,
                                   ReceiptValidator validator,
                                   PaymentRegistrationService registrationService,
                                   AppTransferProperties transferProperties,
                                   AppRetryProperties retryProperties) {
        this.extractor = extractor;
        this.tamperInspector = tamperInspector;
        this.validator = validator;
        this.registrationService = registrationService;
        this.transferProperties = transferProperties;
        this.retryAfterSeconds = retryProperties.retryAfterSeconds();
    }

    public VerifyReceiptResponse verify(byte[] pdfBytes, VerifyReceiptCommand command) {
        TransferReceiptData data;
        try {
            data = extractor.extract(pdfBytes);
        } catch (ReceiptExtractionException ex) {
            return VerifyReceiptResponse.builder(VerificationStatus.TRANSIENT_EXTRACTION_ERROR)
                    .retryAfter(retryAfterSeconds)
                    .build();
        }

        if (!data.isTransferReceipt() || data.amount() == null || data.checkNumber() == null) {
            log.info("PDF not recognised as a transfer receipt for user {}", command.userId());
            return VerifyReceiptResponse.builder(VerificationStatus.UNREADABLE_PDF).build();
        }

        if (transferProperties.rejectOnTamperSuspicion()) {
            TransferTamperInspector.TamperInspection inspection = tamperInspector.inspect(pdfBytes);
            if (inspection.suspicious()) {
                log.warn("Transfer receipt {} flagged by tamper heuristics: {}",
                        data.checkNumber(), inspection.reasons());
                return rejection(VerificationStatus.REJECTED_TAMPER_SUSPECTED, data);
            }
        }

        Optional<VerificationStatus> recipientReject =
                validator.checkRecipient(data.recipientName(), transferProperties.accountNames());
        if (recipientReject.isPresent()) {
            return rejection(recipientReject.get(), data);
        }

        RegistrationCommand registration = new RegistrationCommand(
                data.checkNumber(), data.amount(), data.recipientName(), null,
                data.source(), data.saleDateTime(), command.userId(), command.price(),
                command.useBalance(), command.maxAgeDays(), command.maxOverpay());
        return registrationService.register(registration);
    }

    private VerifyReceiptResponse rejection(VerificationStatus status, TransferReceiptData data) {
        return VerifyReceiptResponse.builder(status)
                .checkNumber(data.checkNumber())
                .amount(data.amount())
                .companyName(data.recipientName())
                .paymentMethod(data.source())
                .build();
    }
}
