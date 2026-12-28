package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanLimitsService;
import com.platform.backend.modules.billing.application.iservices.IPlanOverageService;
import com.platform.backend.modules.billing.domain.enums.PlanCapability;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.billing.domain.exception.PlanLockError;
import com.platform.backend.modules.billing.domain.irepositories.IPlanOverageRepository;
import com.platform.backend.modules.billing.domain.irepositories.IPlanOverageRepository.OngoingEvent;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import com.platform.backend.modules.billing.domain.models.PlanUsage;
import com.platform.backend.modules.events.domain.enums.EventFormatStructure;
import com.platform.backend.shared.infraestructure.tenancy.CurrentTenant;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PlanOverageService implements IPlanOverageService {

    private final IPlanLimitsService planLimitsService;
    private final IPlanOverageRepository overageRepository;

    @Value("${app.security.admin-role-id:}")
    private String administratorRoleId;

    @Transactional
    @Override
    public Set<UUID> lockedEventIds(UUID organizationId) {
        if (organizationId == null) {
            return Set.of();
        }
        PlanLimits limits = planLimitsService.limitsOf(organizationId);
        Integer limit = limits.limitOf(PlanFeature.MAX_ACTIVE_EVENTS);
        boolean advancedFormatsIncluded = limits.includes(PlanCapability.ADVANCED_FORMATS);
        if (limit == null && advancedFormatsIncluded) {
            return Set.of();
        }
        Set<UUID> locked = new LinkedHashSet<>();
        int kept = 0;
        for (OngoingEvent event : overageRepository.findOngoingEventsOldestFirst(organizationId)) {
            if (!advancedFormatsIncluded && usesAdvancedFormat(event)) {
                locked.add(event.id());
            } else if (limit != null && kept >= limit) {
                locked.add(event.id());
            } else {
                kept++;
            }
        }
        return locked;
    }

    @Transactional
    @Override
    public Set<UUID> lockedEventIdsOf(Collection<UUID> organizationIds) {
        return unionOf(organizationIds, this::lockedEventIds);
    }

    @Transactional
    @Override
    public Set<UUID> lockedAdministratorIds(UUID organizationId) {
        if (organizationId == null || !StringUtils.hasText(administratorRoleId)) {
            return Set.of();
        }
        Integer limit = planLimitsService.limitsOf(organizationId).limitOf(PlanFeature.MAX_ADMINISTRATORS);
        if (limit == null) {
            return Set.of();
        }
        return beyond(limit, overageRepository.findAdministratorIdsOldestFirst(
                organizationId, UUID.fromString(administratorRoleId)));
    }

    @Transactional
    @Override
    public Set<UUID> lockedAdministratorIdsOf(Collection<UUID> organizationIds) {
        return unionOf(organizationIds, this::lockedAdministratorIds);
    }

    @Transactional
    @Override
    public Set<UUID> lockedSportComplexIds(UUID organizationId) {
        if (organizationId == null) {
            return Set.of();
        }
        Integer limit = planLimitsService.limitsOf(organizationId).limitOf(PlanFeature.MAX_SPORT_COMPLEXES);
        if (limit == null) {
            return Set.of();
        }
        return beyond(limit, overageRepository.findSportComplexIdsOldestFirst(organizationId));
    }

    @Transactional
    @Override
    public Set<UUID> lockedSportComplexIdsOf(Collection<UUID> organizationIds) {
        return unionOf(organizationIds, this::lockedSportComplexIds);
    }

    @Transactional
    @Override
    public Set<UUID> lockedTeamIds(UUID organizationId) {
        if (organizationId == null) {
            return Set.of();
        }
        Integer limit = planLimitsService.limitsOf(organizationId).limitOf(PlanFeature.MAX_TEAMS);
        if (limit == null) {
            return Set.of();
        }
        return beyond(limit, overageRepository.findActiveTeamIdsOldestFirst(organizationId));
    }

    @Transactional
    @Override
    public Set<UUID> lockedTeamIdsOf(Collection<UUID> organizationIds) {
        return unionOf(organizationIds, this::lockedTeamIds);
    }

    @Transactional
    @Override
    public Set<UUID> lockedRegistrationIds(UUID eventId) {
        UUID organizationId = overageRepository.findOrganizationIdOfEvent(eventId).orElse(null);
        if (organizationId == null) {
            return Set.of();
        }
        Set<UUID> locked = new LinkedHashSet<>();
        Integer limit = planLimitsService.limitsOf(organizationId).limitOf(PlanFeature.MAX_TEAMS_PER_EVENT);
        if (limit != null) {
            locked.addAll(beyond(limit, overageRepository.findRegistrationIdsOldestFirst(eventId)));
        }
        Set<UUID> lockedTeams = lockedTeamIds(organizationId);
        if (!lockedTeams.isEmpty()) {
            locked.addAll(overageRepository.findRegistrationIdsOfTeams(eventId, lockedTeams));
        }
        return locked;
    }

    @Transactional
    @Override
    public boolean isEventLocked(UUID eventId) {
        return overageRepository.findOrganizationIdOfEvent(eventId)
                .map(organizationId -> lockedEventIds(organizationId).contains(eventId))
                .orElse(false);
    }

    @Transactional
    @Override
    public boolean isAdministratorLocked(UUID administratorId, UUID organizationId) {
        return lockedAdministratorIds(organizationId).contains(administratorId);
    }

    @Transactional
    @Override
    public boolean isSportComplexLocked(UUID sportComplexId) {
        return overageRepository.findOrganizationIdOfSportComplex(sportComplexId)
                .map(organizationId -> lockedSportComplexIds(organizationId).contains(sportComplexId))
                .orElse(false);
    }

    @Override
    public Optional<UUID> findEventIdOfMatch(UUID matchId) {
        return overageRepository.findEventIdOfMatch(matchId);
    }

    @Override
    public void requireEventNotLocked(UUID eventId) {
        if (CurrentTenant.scope().restricted() && isEventLocked(eventId)) {
            throw new AccessDeniedException(PlanLockError.PLAN_ITEM_LOCKED.name());
        }
    }

    @Override
    public void requireTeamsWithinPlan(UUID eventId) {
        if (CurrentTenant.scope().restricted() && !lockedRegistrationIds(eventId).isEmpty()) {
            throw new IllegalStateException(PlanLockError.PLAN_TEAMS_OVER_LIMIT.name());
        }
    }

    @Transactional
    @Override
    public List<PlanUsage> usageOf(UUID organizationId) {
        PlanLimits limits = planLimitsService.limitsOf(organizationId);
        return List.of(
                totalTeamsUsage(organizationId, limits),
                eventUsage(organizationId, limits),
                teamsUsage(organizationId, limits),
                sportComplexUsage(organizationId, limits),
                administratorUsage(organizationId, limits));
    }

    private PlanUsage eventUsage(UUID organizationId, PlanLimits limits) {
        long used = overageRepository.findOngoingEventsOldestFirst(organizationId).size();
        return new PlanUsage(PlanFeature.MAX_ACTIVE_EVENTS, used, limits.limitOf(PlanFeature.MAX_ACTIVE_EVENTS),
                lockedEventIds(organizationId).size());
    }

    private PlanUsage totalTeamsUsage(UUID organizationId, PlanLimits limits) {
        long used = overageRepository.findActiveTeamIdsOldestFirst(organizationId).size();
        return new PlanUsage(PlanFeature.MAX_TEAMS, used, limits.limitOf(PlanFeature.MAX_TEAMS),
                lockedTeamIds(organizationId).size());
    }

    /** The most crowded event is the one that says how close the organization is to the limit. */
    private PlanUsage teamsUsage(UUID organizationId, PlanLimits limits) {
        Integer limit = limits.limitOf(PlanFeature.MAX_TEAMS_PER_EVENT);
        Collection<Long> counts = overageRepository.countRegistrationsOfOngoingEvents(organizationId).values();
        long used = counts.stream().mapToLong(Long::longValue).max().orElse(0);
        long locked = limit == null ? 0 : counts.stream().mapToLong(count -> Math.max(0, count - limit)).sum();
        return new PlanUsage(PlanFeature.MAX_TEAMS_PER_EVENT, used, limit, locked);
    }

    private PlanUsage sportComplexUsage(UUID organizationId, PlanLimits limits) {
        long used = overageRepository.findSportComplexIdsOldestFirst(organizationId).size();
        return new PlanUsage(PlanFeature.MAX_SPORT_COMPLEXES, used, limits.limitOf(PlanFeature.MAX_SPORT_COMPLEXES),
                lockedSportComplexIds(organizationId).size());
    }

    private PlanUsage administratorUsage(UUID organizationId, PlanLimits limits) {
        long used = StringUtils.hasText(administratorRoleId)
                ? overageRepository.findAdministratorIdsOldestFirst(organizationId, UUID.fromString(administratorRoleId)).size()
                : 0;
        return new PlanUsage(PlanFeature.MAX_ADMINISTRATORS, used, limits.limitOf(PlanFeature.MAX_ADMINISTRATORS),
                lockedAdministratorIds(organizationId).size());
    }

    private static boolean usesAdvancedFormat(OngoingEvent event) {
        EventFormatStructure structure = EventFormatStructure.fromStored(event.formatStructure());
        return structure != null && structure.isAdvanced();
    }

    /** What is left after the first {@code limit} (the oldest ones, which are kept). */
    private static Set<UUID> beyond(int limit, List<UUID> idsOldestFirst) {
        return new LinkedHashSet<>(idsOldestFirst.stream().skip(limit).toList());
    }

    private static Set<UUID> unionOf(Collection<UUID> organizationIds, java.util.function.Function<UUID, Set<UUID>> locker) {
        Set<UUID> locked = new HashSet<>();
        organizationIds.stream().filter(java.util.Objects::nonNull).distinct()
                .forEach(organizationId -> locked.addAll(locker.apply(organizationId)));
        return locked;
    }
}
