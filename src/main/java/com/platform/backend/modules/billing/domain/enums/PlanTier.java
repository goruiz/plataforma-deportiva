package com.platform.backend.modules.billing.domain.enums;

/**
 * The plans an organization can have, from the smallest to the largest (the order is the one clients show them in).
 * Free costs nothing; every other plan is bought with a payment and lasts until the date that payment covers.
 */
public enum PlanTier {
    FREE,
    BASIC,
    PRO,
    LEAGUE;

    /** Whether the plan is bought with a payment (it has a price and a period). */
    public boolean isPaid() {
        return this != FREE;
    }
}
