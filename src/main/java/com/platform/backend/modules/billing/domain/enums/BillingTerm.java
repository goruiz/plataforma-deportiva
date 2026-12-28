package com.platform.backend.modules.billing.domain.enums;

/**
 * The longer payment terms every paid plan offers with a discount over its usual period (the monthly price of the plan).
 * While the owner has not written one, a term has its default discount.
 * A term counts calendar months, so an annual payment covers a whole year whatever the usual period is.
 */
public enum BillingTerm {
    QUARTERLY(3, 10),
    SEMIANNUAL(6, 15),
    ANNUAL(12, 20);

    private final int months;
    private final int defaultDiscountPercent;

    BillingTerm(int months, int defaultDiscountPercent) {
        this.months = months;
        this.defaultDiscountPercent = defaultDiscountPercent;
    }

    public int months() {
        return months;
    }

    /** The discount this term has while the owner has not written one. */
    public int defaultDiscountPercent() {
        return defaultDiscountPercent;
    }
}
