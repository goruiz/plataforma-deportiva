package com.platform.backend.modules.billing.domain.exception;

/**
 * Why a billing request was refused. The constant's name is the stable code clients receive, so they can show it in
 * their own language.
 */
public enum BillingError {

    /** The caller has no organization (the platform owner), so there is no plan to show or pay. */
    NO_ORGANIZATION,

    /** The Free plan's active events are used up. */
    PLAN_EVENT_LIMIT_REACHED,

    /** The Free plan's teams for one event are used up. */
    PLAN_TEAM_LIMIT_REACHED,

    /** The provider could not be reached or answered something unexpected. */
    PAYMENT_PROVIDER_UNAVAILABLE,

    /** The provider approved a different amount from the one that was charged. */
    PAYMENT_AMOUNT_MISMATCH,

    /** The platform owner changed a plan by hand without saying why. */
    NOTE_REQUIRED,

    /** Days to add or remove outside the allowed range. */
    DAYS_OUT_OF_RANGE,

    /** Not one of the values of {@code AccessOverride}. */
    INVALID_OVERRIDE,

    /** Not one of the values of {@code PaymentStatus}. */
    INVALID_STATUS
}
