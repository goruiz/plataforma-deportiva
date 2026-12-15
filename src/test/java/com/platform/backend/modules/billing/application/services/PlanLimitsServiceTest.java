package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.application.iservices.ISubscriptionService;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.enums.SubscriptionState;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.models.SubscriptionAccess;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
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

    @Mock private ISubscriptionService subscriptionService;
    @Mock private IPlanCatalogService planCatalogService;

    private PlanLimitsService planLimitsService;
    private final UUID organizationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        planLimitsService = new PlanLimitsService(subscriptionService, planCatalogService);
        lenient().when(planCatalogService.limitsOf(PlanTier.FREE)).thenReturn(new PlanLimits(FREE_EVENTS, FREE_TEAMS));
        lenient().when(planCatalogService.limitsOf(PlanTier.PRO)).thenReturn(PlanLimits.UNLIMITED);
    }

    private void givenThePlanIs(PlanTier plan) {
        LocalDateTime now = LocalDateTime.now();
        SubscriptionState state = plan == PlanTier.PRO ? SubscriptionState.ACTIVE : SubscriptionState.FREE;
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
    void requireCanCreateEvent_whenPro_thenNeverCountsAnything() {
        givenThePlanIs(PlanTier.PRO);

        assertThatCode(() -> planLimitsService.requireCanCreateEvent(organizationId, () -> {
            throw new AssertionError("A Pro organization has no limit to count against");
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
    void limitsOf_whenThereIsNoOrganization_thenTheOwnerIsNeverLimited() {
        assertThat(planLimitsService.limitsOf(null).maxActiveEvents()).isNull();
        assertThat(planLimitsService.limitsOf(null).maxTeamsPerEvent()).isNull();
    }
}
