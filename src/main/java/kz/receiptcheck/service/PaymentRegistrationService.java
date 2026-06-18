package kz.receiptcheck.service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import kz.receiptcheck.domain.ReceiptEntity;
import kz.receiptcheck.parser.KaspiDateTimes;
import kz.receiptcheck.repository.ReceiptRepository;
import kz.receiptcheck.web.dto.VerificationStatus;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Shared terminal stage for both verification paths: de-duplicate by check number, enforce
 * the receipt age, evaluate the amount against the price (overpay / underpay / balance), and
 * persist accepted receipts.
 *
 * <p>Persistence rule (from the reference service): only {@code VALID}, {@code BALANCE_TOPPED_UP}
 * and {@code DUPLICATE} register the receipt; every other outcome leaves it re-submittable.
 */
@Service
public class PaymentRegistrationService {

    private static final Logger log = LoggerFactory.getLogger(PaymentRegistrationService.class);

    private final ReceiptRepository receiptRepository;
    private final BalanceService balanceService;
    private final ReceiptValidator validator;

    public PaymentRegistrationService(ReceiptRepository receiptRepository,
                                      BalanceService balanceService,
                                      ReceiptValidator validator) {
        this.receiptRepository = receiptRepository;
        this.balanceService = balanceService;
        this.validator = validator;
    }

    @Transactional
    public VerifyReceiptResponse register(RegistrationCommand command) {
        Optional<ReceiptEntity> existing = receiptRepository.findByCheckNumber(command.checkNumber());
        if (existing.isPresent()) {
            return duplicateResponse(existing.get());
        }

        Optional<VerificationStatus> tooOld = validator.checkAge(command.saleDateTime(), command.maxAgeDays());
        if (tooOld.isPresent()) {
            return rejection(tooOld.get(), command);
        }

        return evaluateAmount(command);
    }

    private VerifyReceiptResponse evaluateAmount(RegistrationCommand command) {
        BigDecimal amount = command.amount();
        BigDecimal price = command.price();

        if (amount.compareTo(price) >= 0) {
            if (validator.exceedsOverpay(amount, price, command.maxOverpay())) {
                return rejection(VerificationStatus.REJECTED_OVERPAY, command);
            }
            persist(command, VerificationStatus.VALID);
            return successResponse(command);
        }

        // amount < price
        if (!command.useBalance()) {
            return rejection(VerificationStatus.REJECTED_UNDERPAY, command).toBuilder()
                    .message("Сумма чека должна быть не меньше " + price.toPlainString() + " тенге.")
                    .build();
        }

        BigDecimal newBalance = balanceService.addAndGet(command.userId(), amount);
        if (newBalance.compareTo(price) >= 0) {
            balanceService.reset(command.userId());
            persist(command, VerificationStatus.VALID);
            return successResponse(command).toBuilder()
                    .balance(BigDecimal.ZERO)
                    .due(BigDecimal.ZERO)
                    .build();
        }

        persist(command, VerificationStatus.BALANCE_TOPPED_UP);
        return VerifyReceiptResponse.builder(VerificationStatus.BALANCE_TOPPED_UP)
                .checkNumber(command.checkNumber())
                .amount(amount)
                .companyName(command.companyName())
                .paymentMethod(command.paymentMethod())
                .balance(newBalance)
                .due(price.subtract(newBalance))
                .build();
    }

    private void persist(RegistrationCommand command, VerificationStatus status) {
        OffsetDateTime saleDate = command.saleDateTime() == null
                ? null
                : command.saleDateTime().atZone(KaspiDateTimes.KASPI_ZONE).toOffsetDateTime();
        ReceiptEntity entity = new ReceiptEntity(command.checkNumber(), command.userId(), command.amount(),
                command.companyName(), command.iinBin(), command.paymentMethod(), saleDate, status);
        try {
            receiptRepository.saveAndFlush(entity);
            log.info("Registered receipt {} for user {} as {}",
                    command.checkNumber(), command.userId(), status);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateReceiptException(command.checkNumber());
        }
    }

    private VerifyReceiptResponse successResponse(RegistrationCommand command) {
        return VerifyReceiptResponse.builder(VerificationStatus.VALID)
                .checkNumber(command.checkNumber())
                .amount(command.amount())
                .companyName(command.companyName())
                .paymentMethod(command.paymentMethod())
                .build();
    }

    private VerifyReceiptResponse rejection(VerificationStatus status, RegistrationCommand command) {
        return VerifyReceiptResponse.builder(status)
                .checkNumber(command.checkNumber())
                .amount(command.amount())
                .companyName(command.companyName())
                .paymentMethod(command.paymentMethod())
                .build();
    }

    private VerifyReceiptResponse duplicateResponse(ReceiptEntity existing) {
        return VerifyReceiptResponse.builder(VerificationStatus.DUPLICATE)
                .checkNumber(existing.getCheckNumber())
                .amount(existing.getAmount())
                .companyName(existing.getCompanyName())
                .paymentMethod(existing.getPaymentMethod())
                .previousUserId(existing.getUserId())
                .build();
    }
}
