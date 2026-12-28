package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.application.iservices.IPlanLimitsService;
import com.platform.backend.modules.billing.application.iservices.ISubscriptionService;
import com.platform.backend.modules.billing.domain.enums.PlanCapability;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.function.LongSupplier;

@Service
@RequiredArgsConstructor
public class PlanLimitsService implements IPlanLimitsService {

    private final ISubscriptionService subscriptionService;
    private final IPlanCatalogService planCatalogService;

    @Override
    public PlanLimits limitsOf(UUID organizationId) {
        if (organizationId == null) {
            return PlanLimits.UNLIMITED;
        }
        PlanTier plan = subscriptionService.accessOf(organizationId).plan();
        PlanLimits limits = planCatalogService.limitsOf(plan);
        return plan == PlanTier.CUSTOM
                ? limits.withLimit(PlanFeature.MAX_TEAMS, subscriptionService.customTeamLimitOf(organizationId))
                : limits;
    }

    @Override
    public void requireRoomFor(UUID organizationId, PlanFeature feature, LongSupplier alreadyUsed) {
        PlanLimits limits = limitsOf(organizationId);
        // The count is only taken when the plan has a limit, so an unlimited plan never pays for it.
        if (limits.limitOf(feature) != null && !limits.allows(feature, alreadyUsed.getAsLong())) {
            throw new IllegalStateException(feature.refusal().name());
        }
    }

    @Override
    public void requireCapability(UUID organizationId, PlanCapability capability) {
        if (!limitsOf(organizationId).includes(capability)) {
            throw new IllegalStateException(capability.refusal().name());
        }
    }
}
