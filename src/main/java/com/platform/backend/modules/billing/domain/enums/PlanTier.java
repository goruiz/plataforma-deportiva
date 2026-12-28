package com.platform.backend.modules.billing.domain.enums;

/**
 * The plans an organization can have, from the smallest to the largest (the order is the one clients show them in).
 * Free costs nothing; every other plan is bought with a payment and lasts until the date that payment covers.
 */
public enum PlanTier {
    FREE,
    BASIC,
    PRO,
    LEAGUE,
    NATIONAL,
    NATIONAL_PLUS,
    /** Quoted to each organization: it has no list price and its teams are agreed when it is activated. */
    CUSTOM;

    /** Whether the plan is bought with a payment (it has a price and a period). */
    public boolean isPaid() {
        return this != FREE;
    }

    /** Whether the plan has a published price; a quoted plan is paid but its amount is agreed case by case. */
    public boolean hasListPrice() {
        return isPaid() && this != CUSTOM;
    }
}
