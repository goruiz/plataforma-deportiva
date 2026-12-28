package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.application.iservices.ISubscriptionService;
import com.platform.backend.modules.billing.domain.enums.PlanCapability;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.enums.SubscriptionState;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import com.platform.backend.modules.billing.domain.models.SubscriptionAccess;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlanLimitsServiceTest {

    private static final int FREE_EVENTS = 1;
    private static final int FREE_TEAMS = 8;
    private static final int FREE_COMPLEXES = 1;
    private static final int FREE_ADMINISTRATORS = 1;

    @Mock private ISubscriptionService subscriptionService;
    @Mock private IPlanCatalogService planCatalogService;

    private PlanLimitsService planLimitsService;
    private final UUID organizationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        planLimitsService = new PlanLimitsService(subscriptionService, planCatalogService);
        lenient().when(planCatalogService.limitsOf(PlanTier.FREE)).thenReturn(PlanLimits.from(Map.of(
                PlanFeature.MAX_ACTIVE_EVENTS, FREE_EVENTS, PlanFeature.MAX_TEAMS_PER_EVENT, FREE_TEAMS,
                PlanFeature.MAX_SPORT_COMPLEXES, FREE_COMPLEXES, PlanFeature.MAX_ADMINISTRATORS, FREE_ADMINISTRATORS),
                List.of()));
        // A plan the owner edited: only the events are limited, and it includes the advanced formats.
        lenient().when(planCatalogService.limitsOf(PlanTier.BASIC)).thenReturn(PlanLimits.from(
                Map.of(PlanFeature.MAX_ACTIVE_EVENTS, 3), List.of(PlanCapability.ADVANCED_FORMATS)));
        lenient().when(planCatalogService.limitsOf(PlanTier.LEAGUE)).thenReturn(PlanLimits.from(Map.of(),
                List.of(PlanCapability.ADVANCED_FORMATS, PlanCapability.EXPORT_REPORTS)));
    }

    private void givenThePlanIs(PlanTier plan) {
        LocalDateTime now = LocalDateTime.now();
        SubscriptionState state = plan.isPaid() ? SubscriptionState.ACTIVE : SubscriptionState.FREE;
        when(subscriptionService.accessOf(organizationId)).thenReturn(new SubscriptionAccess(plan, state, now, now));
    }

    @Test
    void requireCanCreateEvent_whenFreeAndTheOnlyEventIsUsed_thenRefuseIt() {
        givenThePlanIs(PlanTier.FREE);

        assertThatThrownBy(() -> planLimitsService.requireCanCreateEvent(organizationId, () -> FREE_EVENTS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(BillingError.PLAN_EVENT_LIMIT_REACHED.name());
    }

    @Test
    void requireCanCreateEvent_whenFreeAndNoneIsActive_thenAllowIt() {
        givenThePlanIs(PlanTier.FREE);

        assertThatCode(() -> planLimitsService.requireCanCreateEvent(organizationId, () -> 0)).doesNotThrowAnyException();
    }

    @Test
    void requireCanCreateEvent_whenThePlanHasThreeEvents_thenTheFourthIsRefused() {
        givenThePlanIs(PlanTier.BASIC);

        assertThatCode(() -> planLimitsService.requireCanCreateEvent(organizationId, () -> 2)).doesNotThrowAnyException();
        assertThatThrownBy(() -> planLimitsService.requireCanCreateEvent(organizationId, () -> 3))
                .hasMessage(BillingError.PLAN_EVENT_LIMIT_REACHED.name());
    }

    @Test
    void requireRoomFor_whenThePlanHasNoLimitForTheFeature_thenNeverCountsAnything() {
        givenThePlanIs(PlanTier.LEAGUE);

        assertThatCode(() -> planLimitsService.requireCanCreateEvent(organizationId, () -> {
            throw new AssertionError("A plan without that limit has nothing to count against");
        })).doesNotThrowAnyException();
    }

    @Test
    void requireCanEnrollTeam_whenFreeAndTheEventHasEightTeams_thenRefuseTheNinth() {
        givenThePlanIs(PlanTier.FREE);

        assertThatThrownBy(() -> planLimitsService.requireCanEnrollTeam(organizationId, () -> FREE_TEAMS))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(BillingError.PLAN_TEAM_LIMIT_REACHED.name());
        assertThatCode(() -> planLimitsService.requireCanEnrollTeam(organizationId, () -> FREE_TEAMS - 1))
                .doesNotThrowAnyException();
    }

    @Test
    void requireCanCreateSportComplex_whenTheLimitIsUsed_thenRefuseIt() {
        givenThePlanIs(PlanTier.FREE);

        assertThatThrownBy(() -> planLimitsService.requireCanCreateSportComplex(organizationId, () -> FREE_COMPLEXES))
                .hasMessage(BillingError.PLAN_COMPLEX_LIMIT_REACHED.name());
    }

    @Test
    void requireCanAddAdministrator_whenTheLimitIsUsed_thenRefuseIt() {
        givenThePlanIs(PlanTier.FREE);

        assertThatThrownBy(() -> planLimitsService.requireCanAddAdministrator(organizationId, () -> FREE_ADMINISTRATORS))
                .hasMessage(BillingError.PLAN_ADMIN_LIMIT_REACHED.name());
        assertThatCode(() -> planLimitsService.requireCanAddAdministrator(organizationId, () -> 0))
                .doesNotThrowAnyException();
    }

    @Test
    void requireCapability_whenThePlanDoesNotIncludeIt_thenRefuseWithItsOwnCode() {
        givenThePlanIs(PlanTier.FREE);

        assertThatThrownBy(() -> planLimitsService.requireCapability(organizationId, PlanCapability.ADVANCED_FORMATS))
                .hasMessage(BillingError.PLAN_FORMAT_NOT_INCLUDED.name());
        assertThatThrownBy(() -> planLimitsService.requireCapability(organizationId, PlanCapability.EXPORT_REPORTS))
                .hasMessage(BillingError.PLAN_EXPORT_NOT_INCLUDED.name());
    }

    @Test
    void requireCapability_whenThePlanIncludesIt_thenAllowIt() {
        givenThePlanIs(PlanTier.BASIC);

        assertThatCode(() -> planLimitsService.requireCapability(organizationId, PlanCapability.ADVANCED_FORMATS))
                .doesNotThrowAnyException();
    }

    @Test
    void limitsOf_whenThePlanIsQuoted_thenItsTeamsAreTheOnesAgreedWithTheOrganization() {
        givenThePlanIs(PlanTier.CUSTOM);
        when(planCatalogService.limitsOf(PlanTier.CUSTOM)).thenReturn(PlanLimits.from(Map.of(), List.of()));
        when(subscriptionService.customTeamLimitOf(organizationId)).thenReturn(900);

        assertThatCode(() -> planLimitsService.requireCanCreateTeam(organizationId, () -> 899)).doesNotThrowAnyException();
        assertThatThrownBy(() -> planLimitsService.requireCanCreateTeam(organizationId, () -> 900))
                .hasMessage(BillingError.PLAN_TOTAL_TEAMS_REACHED.name());
    }

    @Test
    void limitsOf_whenThereIsNoOrganization_thenTheOwnerIsNeverLimitedAndHasEveryCapability() {
        PlanLimits limits = planLimitsService.limitsOf(null);

        assertThat(limits.limitOf(PlanFeature.MAX_ACTIVE_EVENTS)).isNull();
        assertThat(limits.limitOf(PlanFeature.MAX_TEAMS_PER_EVENT)).isNull();
        assertThat(limits.capabilities()).containsExactlyInAnyOrder(PlanCapability.values());
        assertThatCode(() -> planLimitsService.requireCapability(null, PlanCapability.EXPORT_REPORTS))
                .doesNotThrowAnyException();
    }
}
