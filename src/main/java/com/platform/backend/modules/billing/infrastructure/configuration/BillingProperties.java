package com.platform.backend.modules.billing.infrastructure.configuration;

import com.platform.backend.modules.billing.domain.enums.PlanTier;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Billing settings from {@code app.billing.*}. What a plan costs and allows is not here: the platform owner edits it in
 * the database (see {@code billing_plans}); the price and limits in the properties file only seed that table.
 *
 * @param trialPlan           the paid plan a new organization gets during its trial; Pro when none is configured
 * @param paymentInstructions how an organizer pays the platform owner by hand (bank account, contact...); shown as it is
 *                            in «Mi plan». Blank when nothing was configured.
 */
@ConfigurationProperties(prefix = "app.billing")
public record BillingProperties(int trialMonths, PlanTier trialPlan, int graceDays, String paymentInstructions) {

    public BillingProperties {
        trialPlan = trialPlan == null ? PlanTier.PRO : trialPlan;
        if (!trialPlan.isPaid()) {
            throw new IllegalArgumentException("app.billing.trial-plan must be a paid plan, not " + trialPlan);
        }
    }
}
