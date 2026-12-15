package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.ISubscriptionService;
import com.platform.backend.modules.billing.domain.entities.OrganizationSubscriptionEntity;
import com.platform.backend.modules.billing.domain.enums.AccessOverride;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.irepositories.ISubscriptionRepository;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import com.platform.backend.modules.billing.domain.models.SubscriptionAccess;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import com.platform.backend.modules.billing.presentation.responses.MySubscriptionResponse.MySubscriptionResponse;
import com.platform.backend.modules.billing.presentation.responses.PlanLimitsResponse.PlanLimitsResponse;
import com.platform.backend.modules.billing.presentation.responses.PlanOfferResponse.PlanOfferResponse;
import com.platform.backend.modules.billing.presentation.responses.PlansCatalogResponse.PlansCatalogResponse;
import com.platform.backend.modules.billing.presentation.responses.PriceResponse.PriceResponse;
import com.platform.backend.shared.domain.tenancy.TenantScope;
import com.platform.backend.shared.infraestructure.tenancy.CurrentTenant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SubscriptionService implements ISubscriptionService {

    private final ISubscriptionRepository subscriptionRepository;
    private final SubscriptionAccessCalculator accessCalculator;
    private final BillingProperties properties;

    @Transactional
    @Override
    public void startTrial(UUID organizationId) {
        findOrCreate(organizationId);
    }

    @Transactional
    @Override
    public SubscriptionAccess accessOf(UUID organizationId) {
        return accessCalculator.evaluate(findOrCreate(organizationId), now());
    }

    @Transactional
    @Override
    public MySubscriptionResponse getMine() {
        UUID organizationId = requireCallerOrganization();
        LocalDateTime now = now();
        OrganizationSubscriptionEntity subscription = findOrCreate(organizationId);
        SubscriptionAccess access = accessCalculator.evaluate(subscription, now);
        PlanLimits limits = access.isPro() ? PlanLimits.UNLIMITED : properties.freeLimits();
        return new MySubscriptionResponse(access.plan(), access.state(), subscription.getTrialEndsAt(),
                subscription.getPaidUntil(), access.coveredUntil(), access.graceEndsAt(),
                daysLeft(access.coveredUntil(), now),
                new PlanLimitsResponse(limits.maxActiveEvents(), limits.maxTeamsPerEvent()),
                new PriceResponse(properties.priceCents(), properties.currency(), properties.periodDays()));
    }

    @Override
    public PlansCatalogResponse getPlansCatalog() {
        PlanLimits freeLimits = properties.freeLimits();
        PlanOfferResponse free = new PlanOfferResponse(PlanTier.FREE,
                new PlanLimitsResponse(freeLimits.maxActiveEvents(), freeLimits.maxTeamsPerEvent()), null);
        PlanOfferResponse pro = new PlanOfferResponse(PlanTier.PRO,
                new PlanLimitsResponse(PlanLimits.UNLIMITED.maxActiveEvents(), PlanLimits.UNLIMITED.maxTeamsPerEvent()),
                new PriceResponse(properties.priceCents(), properties.currency(), properties.periodDays()));
        return new PlansCatalogResponse(properties.trialMonths(), properties.graceDays(), List.of(free, pro));
    }

    @Transactional
    @Override
    public void addPaidPeriod(UUID organizationId, int periodDays) {
        findOrCreate(organizationId);
        // The row is locked so two payments confirmed at the same time each add their period, none is lost.
        OrganizationSubscriptionEntity subscription = subscriptionRepository.lockByOrganizationId(organizationId)
                .orElseThrow();
        LocalDateTime start = SubscriptionAccess.renewalStart(subscription.getTrialEndsAt(),
                subscription.getPaidUntil(), now());
        subscription.setPaidUntil(start.plusDays(periodDays));
        subscriptionRepository.save(subscription);
    }

    /** Every organization has a subscription; one that predates billing gets its trial the first time it is needed. */
    OrganizationSubscriptionEntity findOrCreate(UUID organizationId) {
        return subscriptionRepository.findByOrganizationId(organizationId)
                .orElseGet(() -> subscriptionRepository.save(newTrial(organizationId)));
    }

    private OrganizationSubscriptionEntity newTrial(UUID organizationId) {
        OrganizationSubscriptionEntity subscription = new OrganizationSubscriptionEntity();
        subscription.setOrganizationId(organizationId);
        subscription.setTrialEndsAt(now().plusMonths(properties.trialMonths()));
        subscription.setAccessOverride(AccessOverride.NONE);
        return subscription;
    }

    private UUID requireCallerOrganization() {
        TenantScope scope = CurrentTenant.scope();
        if (!scope.restricted() || scope.organizationId() == null) {
            throw new IllegalStateException(BillingError.NO_ORGANIZATION.name());
        }
        return scope.organizationId();
    }

    private long daysLeft(LocalDateTime coveredUntil, LocalDateTime now) {
        if (!coveredUntil.isAfter(now)) {
            return 0;
        }
        return (long) Math.ceil(Duration.between(now, coveredUntil).toHours() / 24.0);
    }

    private LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }
}
