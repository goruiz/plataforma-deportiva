package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.domain.entities.OrganizationSubscriptionEntity;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.enums.SubscriptionState;
import com.platform.backend.modules.billing.domain.irepositories.ISubscriptionRepository;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SubscriptionServiceTest {

    private static final int GRACE_DAYS = 3;

    @Mock private ISubscriptionRepository subscriptionRepository;
    @Mock private IPlanCatalogService planCatalogService;

    private final UUID organizationId = UUID.randomUUID();

    private SubscriptionService serviceWithTrialMonths(int trialMonths) {
        BillingProperties properties = new BillingProperties(trialMonths, PlanTier.PRO, GRACE_DAYS, "");
        return new SubscriptionService(subscriptionRepository, new SubscriptionAccessCalculator(properties),
                properties, planCatalogService);
    }

    private OrganizationSubscriptionEntity createdSubscription() {
        ArgumentCaptor<OrganizationSubscriptionEntity> saved = ArgumentCaptor.forClass(OrganizationSubscriptionEntity.class);
        verify(subscriptionRepository).save(saved.capture());
        return saved.getValue();
    }

    private void expectNewOrganization() {
        when(subscriptionRepository.findByOrganizationId(organizationId)).thenReturn(Optional.empty());
        when(subscriptionRepository.save(any(OrganizationSubscriptionEntity.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void accessOf_whenTheOrganizationIsNewAndThereIsNoTrial_thenItStartsOnFree() {
        expectNewOrganization();

        var access = serviceWithTrialMonths(0).accessOf(organizationId);

        assertThat(access.plan()).isEqualTo(PlanTier.FREE);
        assertThat(access.state()).isEqualTo(SubscriptionState.FREE);
        assertThat(createdSubscription().getTrialEndsAt()).isBefore(LocalDateTime.now());
    }

    @Test
    void accessOf_whenTheOrganizationIsNewAndThereIsATrial_thenItStartsOnTheTrialPlan() {
        expectNewOrganization();

        var access = serviceWithTrialMonths(3).accessOf(organizationId);

        assertThat(access.plan()).isEqualTo(PlanTier.PRO);
        assertThat(access.state()).isEqualTo(SubscriptionState.TRIAL);
    }
}
