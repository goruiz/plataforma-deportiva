package com.platform.backend.modules.billing.domain.exception;

/**
 * Why a billing request was refused. The constant's name is the stable code clients receive, so they can show it in
 * their own language.
 */
public enum BillingError {

    /** The caller has no organization (the platform owner), so there is no plan to show. */
    NO_ORGANIZATION,

    /** The plan's active teams are used up. */
    PLAN_TOTAL_TEAMS_REACHED,

    /** The plan's active events are used up. */
    PLAN_EVENT_LIMIT_REACHED,

    /** The plan's teams for one event are used up. */
    PLAN_TEAM_LIMIT_REACHED,

    /** The plan's sport complexes are used up. */
    PLAN_COMPLEX_LIMIT_REACHED,

    /** The plan's administrator accounts are used up. */
    PLAN_ADMIN_LIMIT_REACHED,

    /** The plan does not include the advanced event formats (only league and knockout). */
    PLAN_FORMAT_NOT_INCLUDED,

    /** The plan does not include exporting reports. */
    PLAN_EXPORT_NOT_INCLUDED,

    /** The platform owner changed a plan by hand without saying why. */
    NOTE_REQUIRED,

    /** Days to add or remove outside the allowed range. */
    DAYS_OUT_OF_RANGE,

    /** Not one of the values of {@code AccessOverride}. */
    INVALID_OVERRIDE,

    /** Not one of the values of {@code PaymentStatus}. */
    INVALID_STATUS,

    /** Not a way of paying by hand: a transfer, cash or a courtesy. */
    INVALID_PAYMENT_METHOD,

    /** The amount received is not within what the system accepts (positive, or zero for a courtesy and only then). */
    AMOUNT_OUT_OF_RANGE,

    /** The last day does not add days to what is covered (nor change the plan), or is further away than the system allows (two years). */
    UNTIL_OUT_OF_RANGE,

    /** The teams agreed for a quoted plan are missing or outside what the system accepts. */
    TEAM_LIMIT_OUT_OF_RANGE,

    /** Not one of the values of {@code PlanTier}, or the free plan where a paid one is needed. */
    INVALID_PLAN,

    /** The price of a paid plan is not a positive amount within what the system accepts. */
    PRICE_OUT_OF_RANGE,

    /** The days a payment covers are outside the allowed range. */
    PERIOD_OUT_OF_RANGE,

    /** The currency is not three letters (ISO 4217). */
    INVALID_CURRENCY,

    /** A limit that is not one of the values of {@code PlanFeature}. */
    UNKNOWN_FEATURE,

    /** A capability that is not one of the values of {@code PlanCapability}. */
    UNKNOWN_CAPABILITY,

    /** A limit with a value below 1 or above what the system accepts (to remove a limit, leave it out). */
    LIMIT_OUT_OF_RANGE,

    /** The same limit listed twice. */
    FEATURE_DUPLICATED,

    /** A term that is not one of the values of {@code BillingTerm}. */
    UNKNOWN_TERM,

    /** The same term listed twice. */
    TERM_DUPLICATED,

    /** A discount below 1 % or above what the system accepts (to remove the offer, leave the term out). */
    DISCOUNT_OUT_OF_RANGE
}
