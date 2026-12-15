package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanLimitsService;
import com.platform.backend.modules.billing.application.iservices.ISubscriptionService;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.function.LongSupplier;

@Service
@RequiredArgsConstructor
public class PlanLimitsService implements IPlanLimitsService {

    private final ISubscriptionService subscriptionService;
    private final BillingProperties properties;

    @Override
    public PlanLimits limitsOf(UUID organizationId) {
        if (organizationId == null || subscriptionService.accessOf(organizationId).isPro()) {
            return PlanLimits.UNLIMITED;
        }
        return properties.freeLimits();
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
