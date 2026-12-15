package com.platform.backend.modules.billing.domain.enums;

/** Why an organization has the plan it has; clients show it as the state of the subscription. */
public enum SubscriptionState {

    /** Pro, inside the trial it starts with. */
    TRIAL,

    /** Pro, covered by a payment. */
    ACTIVE,

    /** Pro for a few more days after the covered date, waiting for the next payment. */
    GRACE,

    /** Free: the trial or the payment ran out. */
    FREE,

    /** Pro because the platform owner turned it on by hand, whatever the dates say. */
    FORCED_PRO,

    /** Free because the platform owner turned it off by hand, whatever the dates say. */
    FORCED_FREE
}
