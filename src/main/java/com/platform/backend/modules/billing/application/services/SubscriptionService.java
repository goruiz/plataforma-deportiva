package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.application.iservices.ISubscriptionService;
import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.entities.OrganizationSubscriptionEntity;
import com.platform.backend.modules.billing.domain.enums.AccessOverride;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.irepositories.ISubscriptionRepository;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import com.platform.backend.modules.billing.domain.models.SubscriptionAccess;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import com.platform.backend.modules.billing.presentation.responses.MySubscriptionResponse.MySubscriptionResponse;
import com.platform.backend.modules.billing.presentation.responses.PlanLimitEntryResponse.PlanLimitEntryResponse;
import com.platform.backend.modules.billing.presentation.responses.PriceResponse.PriceResponse;
import com.platform.backend.shared.domain.tenancy.TenantScope;
import com.platform.backend.shared.infraestructure.tenancy.CurrentTenant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SubscriptionService implements ISubscriptionService {

    private final ISubscriptionRepository subscriptionRepository;
    private final SubscriptionAccessCalculator accessCalculator;
    private final BillingProperties properties;
    private final IPlanCatalogService planCatalogService;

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
    public Integer customTeamLimitOf(UUID organizationId) {
        return findOrCreate(organizationId).getCustomTeamLimit();
    }

    @Transactional
    @Override
    public MySubscriptionResponse getMine() {
        UUID organizationId = requireCallerOrganization();
        LocalDateTime now = now();
        OrganizationSubscriptionEntity subscription = findOrCreate(organizationId);
        SubscriptionAccess access = accessCalculator.evaluate(subscription, now);
        PlanLimits limits = planCatalogService.limitsOf(access.plan());
        if (access.plan() == PlanTier.CUSTOM) {
            limits = limits.withLimit(PlanFeature.MAX_TEAMS, subscription.getCustomTeamLimit());
        }
        return new MySubscriptionResponse(access.plan(), access.state(), subscription.getTrialEndsAt(),
                subscription.getPaidUntil(), access.coveredUntil(), access.graceEndsAt(),
                daysLeft(access.coveredUntil(), now), limitEntries(limits),
                limits.capabilities().stream().sorted().toList(), priceOf(access.plan()),
                StringUtils.hasText(properties.paymentInstructions()) ? properties.paymentInstructions().trim() : null,
                List.of(), false);
    }

    private List<PlanLimitEntryResponse> limitEntries(PlanLimits limits) {
        return limits.limits().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new PlanLimitEntryResponse(entry.getKey(), entry.getValue()))
                .toList();
    }

    /** What a period of the plan costs; the free and the quoted plans have no published price. */
    private PriceResponse priceOf(PlanTier plan) {
        if (!plan.hasListPrice()) {
            return null;
        }
        BillingPlanEntity paidPlan = planCatalogService.paidPlan(plan);
        return PriceResponse.of(paidPlan);
    }

    /** Every organization has a subscription; one that predates billing gets its trial the first time it is needed. */
    OrganizationSubscriptionEntity findOrCreate(UUID organizationId) {
        return subscriptionRepository.findByOrganizationId(organizationId)
                .orElseGet(() -> subscriptionRepository.save(newTrial(organizationId)));
    }

    private OrganizationSubscriptionEntity newTrial(UUID organizationId) {
        OrganizationSubscriptionEntity subscription = new OrganizationSubscriptionEntity();
        subscription.setOrganizationId(organizationId);
        subscription.setTrialEndsAt(computeTrialEnd());
        subscription.setAccessOverride(AccessOverride.NONE);
        subscription.setCoveredPlan(properties.trialPlan());
        return subscription;
    }

    /**
     * Without a trial (trial-months = 0) the organization starts on Free: its trial ends already past the grace days,
     * because the grace period would otherwise keep the trial plan for a few more days.
     */
    private LocalDateTime computeTrialEnd() {
        if (properties.trialMonths() <= 0) {
            return now().minusDays(properties.graceDays() + 1L);
        }
        return now().plusMonths(properties.trialMonths());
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
