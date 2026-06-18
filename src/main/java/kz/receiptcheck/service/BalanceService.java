package kz.receiptcheck.service;

import java.math.BigDecimal;
import kz.receiptcheck.domain.UserBalanceEntity;
import kz.receiptcheck.repository.UserBalanceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manages per-user running balances for the partial-payment (use_balance) flow. */
@Service
public class BalanceService {

    private final UserBalanceRepository repository;

    public BalanceService(UserBalanceRepository repository) {
        this.repository = repository;
    }

    /** Adds {@code amount} to the user's balance, creating the record if needed, and returns the new total. */
    @Transactional
    public BigDecimal addAndGet(String userId, BigDecimal amount) {
        UserBalanceEntity entity = repository.findByUserId(userId)
                .orElseGet(() -> new UserBalanceEntity(userId));
        entity.add(amount);
        repository.save(entity);
        return entity.getBalance();
    }

    /** Resets the user's balance to zero (used when an accumulated balance fully covers the price). */
    @Transactional
    public void reset(String userId) {
        repository.findByUserId(userId).ifPresent(entity -> {
            entity.reset();
            repository.save(entity);
        });
    }

    @Transactional(readOnly = true)
    public BigDecimal getBalance(String userId) {
        return repository.findByUserId(userId)
                .map(UserBalanceEntity::getBalance)
                .orElse(BigDecimal.ZERO);
    }
}
