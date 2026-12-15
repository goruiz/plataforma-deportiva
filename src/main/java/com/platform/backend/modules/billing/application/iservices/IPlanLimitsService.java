package com.platform.backend.modules.billing.application.iservices;

import com.platform.backend.modules.billing.domain.models.PlanLimits;

import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Where the plan is enforced. The services that create things ask here before doing it; the counts are passed as
 * suppliers so nothing is counted for an organization that has no limit. A null organization (the platform owner's own
 * records) is never limited.
 */
public interface IPlanLimitsService {

    PlanLimits limitsOf(UUID organizationId);

    /** @throws IllegalStateException with {@code PLAN_EVENT_LIMIT_REACHED} when the plan has no room for another active event */
    void requireCanCreateEvent(UUID organizationId, LongSupplier activeEvents);

    /** @throws IllegalStateException with {@code PLAN_TEAM_LIMIT_REACHED} when the plan has no room for another team in the event */
    void requireCanEnrollTeam(UUID organizationId, LongSupplier teamsInEvent);
}
