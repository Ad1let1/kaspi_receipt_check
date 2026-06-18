package kz.receiptcheck.repository;

import java.util.Optional;
import kz.receiptcheck.domain.UserBalanceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserBalanceRepository extends JpaRepository<UserBalanceEntity, Long> {

    Optional<UserBalanceEntity> findByUserId(String userId);
}
