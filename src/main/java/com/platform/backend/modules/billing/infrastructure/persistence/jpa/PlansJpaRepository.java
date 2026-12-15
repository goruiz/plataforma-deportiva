package com.platform.backend.modules.billing.infrastructure.persistence.jpa;

import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlansJpaRepository extends JpaRepository<BillingPlanEntity, UUID> {

    Optional<BillingPlanEntity> findByTierAndDeletedAtIsNull(PlanTier tier);

    List<BillingPlanEntity> findAllByDeletedAtIsNull();
}
