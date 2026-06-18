package kz.receiptcheck.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import kz.receiptcheck.domain.UserBalanceEntity;
import kz.receiptcheck.repository.UserBalanceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BalanceServiceTest {

    @Mock
    private UserBalanceRepository repository;

    @Test
    void createsBalanceWhenNoneExists() {
        when(repository.findByUserId("u1")).thenReturn(Optional.empty());
        BalanceService service = new BalanceService(repository);

        BigDecimal result = service.addAndGet("u1", new BigDecimal("500"));

        assertThat(result).isEqualByComparingTo("500");
        ArgumentCaptor<UserBalanceEntity> captor = ArgumentCaptor.forClass(UserBalanceEntity.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getBalance()).isEqualByComparingTo("500");
    }

    @Test
    void accumulatesOntoExistingBalance() {
        UserBalanceEntity existing = new UserBalanceEntity("u1");
        existing.add(new BigDecimal("300"));
        when(repository.findByUserId("u1")).thenReturn(Optional.of(existing));
        BalanceService service = new BalanceService(repository);

        BigDecimal result = service.addAndGet("u1", new BigDecimal("250"));

        assertThat(result).isEqualByComparingTo("550");
        verify(repository).save(any(UserBalanceEntity.class));
    }

    @Test
    void resetZeroesBalance() {
        UserBalanceEntity existing = new UserBalanceEntity("u1");
        existing.add(new BigDecimal("900"));
        when(repository.findByUserId("u1")).thenReturn(Optional.of(existing));
        BalanceService service = new BalanceService(repository);

        service.reset("u1");

        assertThat(existing.getBalance()).isEqualByComparingTo("0");
        verify(repository).save(existing);
    }
}
