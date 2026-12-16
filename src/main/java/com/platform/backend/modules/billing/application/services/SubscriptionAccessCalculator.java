package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.domain.entities.OrganizationSubscriptionEntity;
import com.platform.backend.modules.billing.domain.models.SubscriptionAccess;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/** Applies the configured grace days to a stored subscription, so every caller reads the plan the same way. */
@Component
@RequiredArgsConstructor
public class SubscriptionAccessCalculator {

    private final BillingProperties properties;

    public SubscriptionAccess evaluate(OrganizationSubscriptionEntity subscription, LocalDateTime now) {
        return SubscriptionAccess.evaluate(subscription.getTrialEndsAt(), subscription.getPaidUntil(),
                subscription.getAccessOverride(), subscription.getCoveredPlan(), now, properties.graceDays());
    }
}
