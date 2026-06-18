package kz.receiptcheck.repository;

import java.util.Optional;
import kz.receiptcheck.domain.ReceiptEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReceiptRepository extends JpaRepository<ReceiptEntity, Long> {

    boolean existsByCheckNumber(String checkNumber);

    Optional<ReceiptEntity> findByCheckNumber(String checkNumber);
}
