package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.application.iservices.IPlanLimitsService;
import com.platform.backend.modules.billing.application.iservices.ISubscriptionService;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.exception.BillingError;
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
        return planCatalogService.limitsOf(plan);
    }

    @Override
    public void requireCanCreateEvent(UUID organizationId, LongSupplier activeEvents) {
        PlanLimits limits = limitsOf(organizationId);
        if (limits.maxActiveEvents() != null && !limits.allowsActiveEvents(activeEvents.getAsLong())) {
            throw new IllegalStateException(BillingError.PLAN_EVENT_LIMIT_REACHED.name());
        }
    }

    @Override
    public void requireCanEnrollTeam(UUID organizationId, LongSupplier teamsInEvent) {
        PlanLimits limits = limitsOf(organizationId);
        if (limits.maxTeamsPerEvent() != null && !limits.allowsTeamsInEvent(teamsInEvent.getAsLong())) {
            throw new IllegalStateException(BillingError.PLAN_TEAM_LIMIT_REACHED.name());
        }
    }
}
