package com.platform.backend.modules.billing.infrastructure.persistence.jpa;

import com.platform.backend.modules.billing.domain.entities.PaymentEntity;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentsJpaRepository extends JpaRepository<PaymentEntity, UUID>, JpaSpecificationExecutor<PaymentEntity> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentEntity p where p.clientTransactionId = :clientTransactionId and p.deletedAt is null")
    Optional<PaymentEntity> lockByClientTransactionId(@Param("clientTransactionId") String clientTransactionId);

    @Query("select p.organizationId, max(p.paidAt) from PaymentEntity p "
            + "where p.status = :status and p.deletedAt is null group by p.organizationId")
    List<Object[]> lastPaidAtByOrganization(@Param("status") PaymentStatus status);

    @Modifying
    @Query("update PaymentEntity p set p.status = :expired, p.updatedAt = :now "
            + "where p.status = :pending and p.createdAt < :cutoff and p.deletedAt is null")
    int expirePending(@Param("pending") PaymentStatus pending, @Param("expired") PaymentStatus expired,
                      @Param("cutoff") LocalDateTime cutoff, @Param("now") LocalDateTime now);
}
