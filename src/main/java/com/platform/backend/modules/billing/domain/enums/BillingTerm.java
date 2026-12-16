package com.platform.backend.modules.billing.domain.enums;

/**
 * The longer payment terms a paid plan can offer at their own price, next to the usual period (the monthly price of the plan).
 * A plan without a price for a term simply has no special offer for it: the term costs the usual price times its months.
 * A term counts calendar months, so an annual payment covers a whole year whatever the usual period is.
 */
public enum BillingTerm {
    QUARTERLY(3),
    SEMIANNUAL(6),
    ANNUAL(12);

    private final int months;

    BillingTerm(int months) {
        this.months = months;
    }

    public int months() {
        return months;
    }
}
