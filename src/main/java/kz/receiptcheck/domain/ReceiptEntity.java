package kz.receiptcheck.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import kz.receiptcheck.web.dto.VerificationStatus;

/** A registered receipt. Persisted only for accepted / balance / duplicate outcomes. */
@Entity
@Table(name = "receipt")
public class ReceiptEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "check_number", nullable = false, unique = true, length = 64)
    private String checkNumber;

    @Column(name = "user_id", nullable = false, length = 128)
    private String userId;

    @Column(name = "amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "company_name", length = 512)
    private String companyName;

    @Column(name = "iin_bin", length = 12)
    private String iinBin;

    @Column(name = "payment_method", length = 128)
    private String paymentMethod;

    @Column(name = "sale_date")
    private OffsetDateTime saleDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 64)
    private VerificationStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ReceiptEntity() {
        // for JPA
    }

    public ReceiptEntity(String checkNumber, String userId, BigDecimal amount, String companyName,
                         String iinBin, String paymentMethod, OffsetDateTime saleDate,
                         VerificationStatus status) {
        this.checkNumber = checkNumber;
        this.userId = userId;
        this.amount = amount;
        this.companyName = companyName;
        this.iinBin = iinBin;
        this.paymentMethod = paymentMethod;
        this.saleDate = saleDate;
        this.status = status;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getCheckNumber() {
        return checkNumber;
    }

    public String getUserId() {
        return userId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCompanyName() {
        return companyName;
    }

    public String getIinBin() {
        return iinBin;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public OffsetDateTime getSaleDate() {
        return saleDate;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
