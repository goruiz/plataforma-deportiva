package com.platform.backend.modules.billing.infrastructure.persistence.jpa;

import com.platform.backend.modules.billing.domain.entities.PaymentEntity;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PaymentsJpaRepository extends JpaRepository<PaymentEntity, UUID>, JpaSpecificationExecutor<PaymentEntity> {

    @Query("select p.organizationId, max(p.paidAt) from PaymentEntity p "
            + "where p.status = :status and p.deletedAt is null group by p.organizationId")
    List<Object[]> lastPaidAtByOrganization(@Param("status") PaymentStatus status);
}
