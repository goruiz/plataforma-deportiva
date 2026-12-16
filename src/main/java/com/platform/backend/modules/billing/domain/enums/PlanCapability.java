package com.platform.backend.modules.billing.domain.enums;

import com.platform.backend.modules.billing.domain.exception.BillingError;

/**
 * What a plan includes or leaves out (a checkbox, unlike {@link PlanFeature} which carries a number). The platform owner
 * ticks the ones each plan has. A new capability is a new value here plus the place that checks it.
 */
public enum PlanCapability {
    /** Every event format; without it only the basic structures (league and knockout) can be chosen. */
    ADVANCED_FORMATS(BillingError.PLAN_FORMAT_NOT_INCLUDED),
    /** Downloading the PDF and Excel reports of an event. */
    EXPORT_REPORTS(BillingError.PLAN_EXPORT_NOT_INCLUDED);

    private final BillingError refusal;

    PlanCapability(BillingError refusal) {
        this.refusal = refusal;
    }

    /** What clients receive when an organization uses it without having it. */
    public BillingError refusal() {
        return refusal;
    }
}
