package kz.receiptcheck.service;

import java.util.Optional;
import kz.receiptcheck.client.KaspiReceiptClient;
import kz.receiptcheck.client.KaspiReceiptData;
import kz.receiptcheck.client.exception.KaspiReceiptNotFoundException;
import kz.receiptcheck.client.exception.KaspiTransientException;
import kz.receiptcheck.config.AppRetryProperties;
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
    private final KaspiReceiptClient kaspiReceiptClient;
    private final PaymentRegistrationService registrationService;
    private final int retryAfterSeconds;

    public ReceiptVerificationService(PdfReceiptParser pdfReceiptParser,
                                      KaspiReceiptClient kaspiReceiptClient,
                                      PaymentRegistrationService registrationService,
                                      AppRetryProperties retryProperties) {
        this.pdfReceiptParser = pdfReceiptParser;
        this.kaspiReceiptClient = kaspiReceiptClient;
        this.registrationService = registrationService;
        this.retryAfterSeconds = retryProperties.retryAfterSeconds();
    }

    public VerifyReceiptResponse verify(VerifyReceiptCommand command) {
        ParsedReceipt parsed;
        try {
            parsed = pdfReceiptParser.parse(command.pdfBytes());
        } catch (ReceiptParseException ex) {
            log.debug("No Kaspi QR found in uploaded PDF: {}", ex.getMessage());
            return VerifyReceiptResponse.builder(VerificationStatus.UNREADABLE_PDF).build();
        }

        KaspiReceiptData kaspi;
        try {
            kaspi = kaspiReceiptClient.fetch(parsed.checkNumber(), parsed.kaspiPath());
        } catch (KaspiTransientException ex) {
            return VerifyReceiptResponse.builder(VerificationStatus.TRANSIENT_KASPI_ERROR)
                    .checkNumber(parsed.checkNumber())
                    .retryAfter(retryAfterSeconds)
                    .build();
        } catch (KaspiReceiptNotFoundException ex) {
            return VerifyReceiptResponse.builder(VerificationStatus.RECEIPT_NOT_FOUND)
                    .checkNumber(parsed.checkNumber())
                    .build();
        }

        if (parsed.pdfAmount() != null && kaspi.amount() != null
                && parsed.pdfAmount().compareTo(kaspi.amount()) != 0) {
            return rejection(VerificationStatus.REJECTED_AMOUNT_MISMATCH, kaspi);
        }

        Optional<VerificationStatus> sellerReject = checkSeller(kaspi, command.iin(), command.sellerName());
        if (sellerReject.isPresent()) {
            return rejection(sellerReject.get(), kaspi);
        }

        RegistrationCommand registration = new RegistrationCommand(
                kaspi.checkNumber(), kaspi.amount(), kaspi.sellerName(), kaspi.iinBin(),
                kaspi.paymentMethod(), parsed.saleDateTime(), command.userId(), command.price(),
                command.useBalance(), command.maxAgeDays(), command.maxOverpay());
        return registrationService.register(registration);
    }

    private static Optional<VerificationStatus> checkSeller(KaspiReceiptData data, String iin, String sellerName) {
        if (iin != null && !iin.isBlank()) {
            if (data.iinBin() == null || !iin.trim().equals(data.iinBin().trim())) {
                return Optional.of(VerificationStatus.REJECTED_IIN_MISMATCH);
            }
            return Optional.empty();
        }
        if (sellerName != null && !sellerName.isBlank()) {
            if (data.sellerName() == null
                    || !data.sellerName().trim().equalsIgnoreCase(sellerName.trim())) {
                return Optional.of(VerificationStatus.REJECTED_SELLER_MISMATCH);
            }
        }
        return Optional.empty();
    }

    private static VerifyReceiptResponse rejection(VerificationStatus status, KaspiReceiptData kaspi) {
        return VerifyReceiptResponse.builder(status)
                .checkNumber(kaspi.checkNumber())
                .amount(kaspi.amount())
                .companyName(kaspi.sellerName())
                .paymentMethod(kaspi.paymentMethod())
                .build();
    }
}
