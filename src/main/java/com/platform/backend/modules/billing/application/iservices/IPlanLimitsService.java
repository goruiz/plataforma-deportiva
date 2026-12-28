package com.platform.backend.modules.billing.application.iservices;

import com.platform.backend.modules.billing.domain.enums.PlanCapability;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.billing.domain.models.PlanLimits;

import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Where the plan is enforced. The services that create things ask here before doing it; the counts are passed as
 * suppliers so nothing is counted for an organization that has no limit. A null organization (the platform owner's own
 * records) is never limited. Every refusal is an {@link IllegalStateException} whose message is the code the clients
 * receive (the {@code refusal} of the {@link PlanFeature} or {@link PlanCapability} involved).
 */
public interface IPlanLimitsService {

    PlanLimits limitsOf(UUID organizationId);

    /** Refuses when the plan has no room for one more of the feature, given how many the organization already has. */
    void requireRoomFor(UUID organizationId, PlanFeature feature, LongSupplier alreadyUsed);

    /** Refuses when the plan of the organization does not include the capability. */
    void requireCapability(UUID organizationId, PlanCapability capability);

    /** @throws IllegalStateException with {@code PLAN_TOTAL_TEAMS_REACHED} when the plan has no room for another active team */
    default void requireCanCreateTeam(UUID organizationId, LongSupplier activeTeams) {
        requireRoomFor(organizationId, PlanFeature.MAX_TEAMS, activeTeams);
    }

    /** @throws IllegalStateException with {@code PLAN_EVENT_LIMIT_REACHED} when the plan has no room for another active event */
    default void requireCanCreateEvent(UUID organizationId, LongSupplier activeEvents) {
        requireRoomFor(organizationId, PlanFeature.MAX_ACTIVE_EVENTS, activeEvents);
    }

    /** @throws IllegalStateException with {@code PLAN_TEAM_LIMIT_REACHED} when the plan has no room for another team in the event */
    default void requireCanEnrollTeam(UUID organizationId, LongSupplier teamsInEvent) {
        requireRoomFor(organizationId, PlanFeature.MAX_TEAMS_PER_EVENT, teamsInEvent);
    }

    /** @throws IllegalStateException with {@code PLAN_COMPLEX_LIMIT_REACHED} when the plan has no room for another sport complex */
    default void requireCanCreateSportComplex(UUID organizationId, LongSupplier sportComplexes) {
        requireRoomFor(organizationId, PlanFeature.MAX_SPORT_COMPLEXES, sportComplexes);
    }

    /** @throws IllegalStateException with {@code PLAN_ADMIN_LIMIT_REACHED} when the plan has no room for another administrator */
    default void requireCanAddAdministrator(UUID organizationId, LongSupplier administrators) {
        requireRoomFor(organizationId, PlanFeature.MAX_ADMINISTRATORS, administrators);
    }
}
