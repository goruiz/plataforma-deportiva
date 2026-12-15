package com.platform.backend.modules.billing.domain.irepositories;

import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.enums.PlanTier;

import java.util.List;
import java.util.Optional;

public interface IPlanRepository {

    BillingPlanEntity save(BillingPlanEntity plan);

    Optional<BillingPlanEntity> findByTier(PlanTier tier);

    List<BillingPlanEntity> findAll();
}
