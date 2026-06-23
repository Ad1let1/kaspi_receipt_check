package kz.receiptcheck.service;

import java.util.Optional;
import kz.receiptcheck.client.KaspiReceiptClient;
import kz.receiptcheck.client.KaspiReceiptData;
import kz.receiptcheck.client.exception.KaspiReceiptNotFoundException;
import kz.receiptcheck.client.exception.KaspiTransientException;
import kz.receiptcheck.config.AppRetryProperties;
import kz.receiptcheck.parser.ParsedReceipt;
import kz.receiptcheck.web.dto.VerificationStatus;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.springframework.stereotype.Service;

/**
 * Verifies a fiscal (QR-bearing) Kaspi receipt: fetch authoritative data from Kaspi, cross-check
 * the amount, validate the seller, then hand off to {@link PaymentRegistrationService} for dedupe,
 * age, amount/balance evaluation, and persistence.
 */
@Service
public class FiscalReceiptVerifier {

    private final KaspiReceiptClient kaspiReceiptClient;
    private final ReceiptValidator validator;
    private final PaymentRegistrationService registrationService;
    private final int retryAfterSeconds;

    public FiscalReceiptVerifier(KaspiReceiptClient kaspiReceiptClient,
                                 ReceiptValidator validator,
                                 PaymentRegistrationService registrationService,
                                 AppRetryProperties retryProperties) {
        this.kaspiReceiptClient = kaspiReceiptClient;
        this.validator = validator;
        this.registrationService = registrationService;
        this.retryAfterSeconds = retryProperties.retryAfterSeconds();
    }

    public VerifyReceiptResponse verify(ParsedReceipt parsed, VerifyReceiptCommand command) {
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

        Optional<VerificationStatus> amountMismatch =
                validator.checkAmountConsistency(parsed.pdfAmount(), kaspi.amount());
        if (amountMismatch.isPresent()) {
            return rejection(amountMismatch.get(), kaspi);
        }

        Optional<VerificationStatus> sellerReject =
                validator.checkSeller(kaspi, command.iin(), command.sellerName());
        if (sellerReject.isPresent()) {
            return rejection(sellerReject.get(), kaspi);
        }

        RegistrationCommand registration = new RegistrationCommand(
                kaspi.checkNumber(), kaspi.amount(), kaspi.sellerName(), kaspi.iinBin(),
                kaspi.paymentMethod(), parsed.saleDateTime(), command.userId(), command.price(),
                command.useBalance(), command.maxAgeDays(), command.maxOverpay());
        return registrationService.register(registration);
    }

    private VerifyReceiptResponse rejection(VerificationStatus status, KaspiReceiptData kaspi) {
        return VerifyReceiptResponse.builder(status)
                .checkNumber(kaspi.checkNumber())
                .amount(kaspi.amount())
                .companyName(kaspi.sellerName())
                .paymentMethod(kaspi.paymentMethod())
                .build();
    }
}
