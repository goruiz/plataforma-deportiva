package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanLimitsService;
import com.platform.backend.modules.billing.domain.enums.PlanCapability;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.billing.domain.exception.PlanLockError;
import com.platform.backend.modules.billing.domain.irepositories.IPlanOverageRepository;
import com.platform.backend.modules.billing.domain.irepositories.IPlanOverageRepository.OngoingEvent;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import com.platform.backend.modules.billing.domain.models.PlanUsage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlanOverageServiceTest {

    private static final String ADVANCED_STRUCTURE = "GROUPS_KNOCKOUT";
    private static final String BASIC_STRUCTURE = "ROUND_ROBIN";

    @Mock private IPlanLimitsService planLimitsService;
    @Mock private IPlanOverageRepository overageRepository;

    private PlanOverageService service;
    private final UUID organizationId = UUID.randomUUID();
    private final UUID administratorRoleId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new PlanOverageService(planLimitsService, overageRepository);
        ReflectionTestUtils.setField(service, "administratorRoleId", administratorRoleId.toString());
    }

    private void givenLimits(Map<PlanFeature, Integer> limits, PlanCapability... capabilities) {
        when(planLimitsService.limitsOf(organizationId)).thenReturn(PlanLimits.from(limits, List.of(capabilities)));
    }

    private static OngoingEvent event(UUID id, String structure) {
        return new OngoingEvent(id, structure);
    }

    @Test
    void anUnlimitedPlanWithAdvancedFormatsLocksNothingAndReadsNoEvents() {
        givenLimits(Map.of(), PlanCapability.ADVANCED_FORMATS);

        assertThat(service.lockedEventIds(organizationId)).isEmpty();
        verify(overageRepository, never()).findOngoingEventsOldestFirst(organizationId);
    }

    @Test
    void theOldestEventsStayAndTheRestAreLocked() {
        UUID oldest = UUID.randomUUID();
        UUID middle = UUID.randomUUID();
        UUID newest = UUID.randomUUID();
        givenLimits(Map.of(PlanFeature.MAX_ACTIVE_EVENTS, 1), PlanCapability.ADVANCED_FORMATS);
        when(overageRepository.findOngoingEventsOldestFirst(organizationId)).thenReturn(List.of(
                event(oldest, BASIC_STRUCTURE), event(middle, BASIC_STRUCTURE), event(newest, BASIC_STRUCTURE)));

        assertThat(service.lockedEventIds(organizationId)).containsExactly(middle, newest);
    }

    @Test
    void anEventWithAFormatTheNewPlanLacksIsLockedAndDoesNotTakeAPlace() {
        UUID advanced = UUID.randomUUID();
        UUID basic = UUID.randomUUID();
        givenLimits(Map.of(PlanFeature.MAX_ACTIVE_EVENTS, 1));
        when(overageRepository.findOngoingEventsOldestFirst(organizationId)).thenReturn(List.of(
                event(advanced, ADVANCED_STRUCTURE), event(basic, BASIC_STRUCTURE)));

        assertThat(service.lockedEventIds(organizationId)).containsExactly(advanced);
    }

    @Test
    void aFormatlessEventIsNeverLockedForItsFormat() {
        UUID noFormat = UUID.randomUUID();
        givenLimits(Map.of());
        when(overageRepository.findOngoingEventsOldestFirst(organizationId)).thenReturn(List.of(event(noFormat, null)));

        assertThat(service.lockedEventIds(organizationId)).isEmpty();
    }

    @Test
    void theOrganizationOfTheOwnerHasNothingLocked() {
        assertThat(service.lockedEventIds(null)).isEmpty();
        assertThat(service.lockedAdministratorIds(null)).isEmpty();
        assertThat(service.lockedSportComplexIds(null)).isEmpty();
    }

    @Test
    void theFirstCreatedAdministratorsStay() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        givenLimits(Map.of(PlanFeature.MAX_ADMINISTRATORS, 1));
        when(overageRepository.findAdministratorIdsOldestFirst(organizationId, administratorRoleId))
                .thenReturn(List.of(first, second, third));

        assertThat(service.lockedAdministratorIds(organizationId)).containsExactly(second, third);
        assertThat(service.isAdministratorLocked(first, organizationId)).isFalse();
        assertThat(service.isAdministratorLocked(second, organizationId)).isTrue();
    }

    @Test
    void withoutAnAdministratorLimitNobodyIsLocked() {
        givenLimits(Map.of());

        assertThat(service.lockedAdministratorIds(organizationId)).isEmpty();
        verify(overageRepository, never()).findAdministratorIdsOldestFirst(organizationId, administratorRoleId);
    }

    @Test
    void theOldestSportComplexesStay() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        givenLimits(Map.of(PlanFeature.MAX_SPORT_COMPLEXES, 1));
        when(overageRepository.findSportComplexIdsOldestFirst(organizationId)).thenReturn(List.of(first, second));

        assertThat(service.lockedSportComplexIds(organizationId)).containsExactly(second);
    }

    @Test
    void theOldestRegistrationsOfAnEventStay() {
        UUID eventId = UUID.randomUUID();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        givenLimits(Map.of(PlanFeature.MAX_TEAMS_PER_EVENT, 2));
        when(overageRepository.findOrganizationIdOfEvent(eventId)).thenReturn(Optional.of(organizationId));
        when(overageRepository.findRegistrationIdsOldestFirst(eventId)).thenReturn(List.of(first, second, third));

        assertThat(service.lockedRegistrationIds(eventId)).containsExactly(third);
    }

    @Test
    void anEventOfNobodyIsNeverLocked() {
        UUID eventId = UUID.randomUUID();
        when(overageRepository.findOrganizationIdOfEvent(eventId)).thenReturn(Optional.empty());

        assertThat(service.isEventLocked(eventId)).isFalse();
    }

    @Test
    void usageSaysHowMuchIsUsedAndHowMuchIsLocked() {
        UUID crowded = UUID.randomUUID();
        UUID quiet = UUID.randomUUID();
        givenLimits(Map.of(PlanFeature.MAX_ACTIVE_EVENTS, 1, PlanFeature.MAX_TEAMS_PER_EVENT, 8));
        when(overageRepository.findOngoingEventsOldestFirst(organizationId)).thenReturn(List.of(
                event(crowded, BASIC_STRUCTURE), event(quiet, BASIC_STRUCTURE)));
        when(overageRepository.countRegistrationsOfOngoingEvents(organizationId)).thenReturn(Map.of(crowded, 12L, quiet, 3L));
        when(overageRepository.findSportComplexIdsOldestFirst(organizationId)).thenReturn(List.of(UUID.randomUUID()));
        when(overageRepository.findAdministratorIdsOldestFirst(organizationId, administratorRoleId))
                .thenReturn(List.of(UUID.randomUUID(), UUID.randomUUID()));

        List<PlanUsage> usage = service.usageOf(organizationId);

        assertThat(usage).containsExactly(
                new PlanUsage(PlanFeature.MAX_TEAMS, 0, null, 0),
                new PlanUsage(PlanFeature.MAX_ACTIVE_EVENTS, 2, 1, 1),
                new PlanUsage(PlanFeature.MAX_TEAMS_PER_EVENT, 12, 8, 4),
                new PlanUsage(PlanFeature.MAX_SPORT_COMPLEXES, 1, null, 0),
                new PlanUsage(PlanFeature.MAX_ADMINISTRATORS, 2, null, 0));
    }

    @Test
    void theNewestTeamsOverTheTotalAreLocked() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        givenLimits(Map.of(PlanFeature.MAX_TEAMS, 2));
        when(overageRepository.findActiveTeamIdsOldestFirst(organizationId)).thenReturn(List.of(first, second, third));

        assertThat(service.lockedTeamIds(organizationId)).containsExactly(third);
    }

    @Test
    void theRegistrationOfALockedTeamIsLockedToo() {
        UUID eventId = UUID.randomUUID();
        UUID keptTeam = UUID.randomUUID();
        UUID lockedTeam = UUID.randomUUID();
        UUID registration = UUID.randomUUID();
        givenLimits(Map.of(PlanFeature.MAX_TEAMS, 1));
        when(overageRepository.findOrganizationIdOfEvent(eventId)).thenReturn(Optional.of(organizationId));
        when(overageRepository.findActiveTeamIdsOldestFirst(organizationId)).thenReturn(List.of(keptTeam, lockedTeam));
        when(overageRepository.findRegistrationIdsOfTeams(eventId, Set.of(lockedTeam))).thenReturn(List.of(registration));

        assertThat(service.lockedRegistrationIds(eventId)).containsExactly(registration);
    }

    @Test
    void theLockCodesAreTheOnesTheClientsReceive() {
        assertThat(PlanLockError.valueOf("PLAN_ADMIN_LOCKED")).isNotNull();
        assertThat(PlanLockError.valueOf("PLAN_ITEM_LOCKED")).isNotNull();
        assertThat(PlanLockError.valueOf("EVENT_UNAVAILABLE")).isNotNull();
        assertThat(PlanLockError.valueOf("PLAN_TEAMS_OVER_LIMIT")).isNotNull();
    }
}
