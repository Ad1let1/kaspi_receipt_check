package kz.receiptcheck.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import kz.receiptcheck.domain.UserBalanceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface UserBalanceRepository extends JpaRepository<UserBalanceEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserBalanceEntity> findByUserId(String userId);
}
