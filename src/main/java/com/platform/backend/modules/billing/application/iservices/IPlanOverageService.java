package com.platform.backend.modules.billing.application.iservices;

import com.platform.backend.modules.billing.domain.models.PlanUsage;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * What an organization has beyond what its plan covers. Nothing is stored: when a plan ends or goes down, the oldest
 * items (by creation time) stay within the limit and the rest are <em>locked</em> until the plan covers them again or
 * they are deleted. Paying brings the old plan back and every item is unlocked on the next request. Only upcoming or
 * ongoing events can be locked: a finished one is never in the way of the plan.
 * <p>
 * An organization of null (the platform owner's own records) is never over a limit.
 */
public interface IPlanOverageService {

    /** The events that no longer fit: over the plan's active events, or using a format the plan does not include. */
    Set<UUID> lockedEventIds(UUID organizationId);

    Set<UUID> lockedEventIdsOf(Collection<UUID> organizationIds);

    /** The administrator accounts over the plan's limit; the oldest one is always kept. */
    Set<UUID> lockedAdministratorIds(UUID organizationId);

    Set<UUID> lockedAdministratorIdsOf(Collection<UUID> organizationIds);

    Set<UUID> lockedSportComplexIds(UUID organizationId);

    Set<UUID> lockedSportComplexIdsOf(Collection<UUID> organizationIds);

    /** The active teams over the plan's total (the oldest ones stay); they cannot be enrolled in events. */
    Set<UUID> lockedTeamIds(UUID organizationId);

    Set<UUID> lockedTeamIdsOf(Collection<UUID> organizationIds);

    /** The registrations of an event beyond the teams its plan allows per event, and those of locked teams. */
    Set<UUID> lockedRegistrationIds(UUID eventId);

    boolean isEventLocked(UUID eventId);

    boolean isAdministratorLocked(UUID administratorId, UUID organizationId);

    boolean isSportComplexLocked(UUID sportComplexId);

    /** The event a match belongs to, whoever asks. */
    java.util.Optional<UUID> findEventIdOfMatch(UUID matchId);

    /** @throws org.springframework.security.access.AccessDeniedException {@code PLAN_ITEM_LOCKED} when a non-owner changes a locked event */
    void requireEventNotLocked(UUID eventId);

    /** @throws IllegalStateException {@code PLAN_TEAMS_OVER_LIMIT} when the event has teams over the plan's limit */
    void requireTeamsWithinPlan(UUID eventId);

    /** How much of each limit the organization uses, in the order of the features. */
    List<PlanUsage> usageOf(UUID organizationId);
}
