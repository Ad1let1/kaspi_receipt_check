package kz.receiptcheck.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Optional;
import kz.receiptcheck.domain.ReceiptEntity;
import kz.receiptcheck.domain.UserBalanceEntity;
import kz.receiptcheck.parser.KaspiDateTimes;
import kz.receiptcheck.repository.ReceiptRepository;
import kz.receiptcheck.repository.UserBalanceRepository;
import kz.receiptcheck.web.dto.VerificationStatus;
import kz.receiptcheck.web.dto.VerifyReceiptResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Terminal stage of the verification pipeline: dedup by check number, enforce receipt age,
 * evaluate amount against the price (overpay / underpay / balance accumulation), and persist.
 *
 * <p>Persistence rule: only {@code VALID}, {@code BALANCE_TOPPED_UP} and {@code DUPLICATE}
 * write to the receipt table. Every other outcome leaves the receipt re-submittable.
 */
@Service
public class PaymentRegistrationService {

    private static final Logger log = LoggerFactory.getLogger(PaymentRegistrationService.class);

    private final ReceiptRepository receiptRepository;
    private final UserBalanceRepository userBalanceRepository;

    public PaymentRegistrationService(ReceiptRepository receiptRepository,
                                      UserBalanceRepository userBalanceRepository) {
        this.receiptRepository = receiptRepository;
        this.userBalanceRepository = userBalanceRepository;
    }

    @Transactional
    public VerifyReceiptResponse register(RegistrationCommand command) {
        Optional<ReceiptEntity> existing = receiptRepository.findByCheckNumber(command.checkNumber());
        if (existing.isPresent()) {
            return duplicateResponse(existing.get());
        }

        if (isTooOld(command.saleDateTime(), command.maxAgeDays())) {
            return rejection(VerificationStatus.REJECTED_TOO_OLD, command);
        }

        return evaluateAmount(command);
    }

    private VerifyReceiptResponse evaluateAmount(RegistrationCommand command) {
        BigDecimal amount = command.amount();
        BigDecimal price = command.price();

        if (amount.compareTo(price) >= 0) {
            if (exceedsOverpay(amount, price, command.maxOverpay())) {
                return rejection(VerificationStatus.REJECTED_OVERPAY, command);
            }
            persist(command, VerificationStatus.VALID);
            return successResponse(command);
        }

        // amount < price
        if (!command.useBalance()) {
            return VerifyReceiptResponse.builder(VerificationStatus.REJECTED_UNDERPAY)
                    .checkNumber(command.checkNumber())
                    .amount(amount)
                    .companyName(command.companyName())
                    .paymentMethod(command.paymentMethod())
                    .message("Сумма чека должна быть не меньше " + price.toPlainString() + " тенге.")
                    .build();
        }

        UserBalanceEntity entity = userBalanceRepository.findByUserId(command.userId())
                .orElseGet(() -> new UserBalanceEntity(command.userId()));
        BigDecimal newBalance = entity.getBalance().add(amount);

        if (newBalance.compareTo(price) >= 0) {
            // Bug fix: also check overpay against the accumulated balance, not just per-payment.
            if (exceedsOverpay(newBalance, price, command.maxOverpay())) {
                return rejection(VerificationStatus.REJECTED_OVERPAY, command);
            }
            entity.reset();
            userBalanceRepository.save(entity);
            persist(command, VerificationStatus.VALID);
            return VerifyReceiptResponse.builder(VerificationStatus.VALID)
                    .checkNumber(command.checkNumber())
                    .amount(amount)
                    .companyName(command.companyName())
                    .paymentMethod(command.paymentMethod())
                    .balance(BigDecimal.ZERO)
                    .due(BigDecimal.ZERO)
                    .build();
        }

        entity.add(amount);
        userBalanceRepository.save(entity);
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

    private static boolean isTooOld(LocalDateTime saleDateTime, int maxAgeDays) {
        if (saleDateTime == null) return false;
        LocalDateTime cutoff = LocalDateTime.now(KaspiDateTimes.KASPI_ZONE).minusDays(maxAgeDays);
        return saleDateTime.isBefore(cutoff);
    }

    private static boolean exceedsOverpay(BigDecimal amount, BigDecimal price, BigDecimal maxOverpay) {
        return maxOverpay != null && amount.compareTo(price.add(maxOverpay)) > 0;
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
