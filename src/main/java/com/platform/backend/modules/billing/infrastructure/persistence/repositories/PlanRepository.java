package com.platform.backend.modules.billing.infrastructure.persistence.repositories;

import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.irepositories.IPlanRepository;
import com.platform.backend.modules.billing.infrastructure.persistence.jpa.PlansJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class PlanRepository implements IPlanRepository {

    private final PlansJpaRepository jpaRepository;

    @Override
    public BillingPlanEntity save(BillingPlanEntity plan) {
        return jpaRepository.save(plan);
    }

    @Override
    public Optional<BillingPlanEntity> findByTier(PlanTier tier) {
        return jpaRepository.findByTierAndDeletedAtIsNull(tier);
    }

    @Override
    public List<BillingPlanEntity> findAll() {
        return jpaRepository.findAllByDeletedAtIsNull();
    }
}
