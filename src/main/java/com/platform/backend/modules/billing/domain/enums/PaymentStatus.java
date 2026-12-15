package com.platform.backend.modules.billing.domain.enums;

/**
 * A payment registered by hand is born {@code PAID}. The other states belong to the automatic checkout that was
 * removed: they stay so the payments already stored still load.
 */
public enum PaymentStatus {

    /** The buyer was sent to the checkout and has not come back yet. */
    PENDING,

    /** The money was received and the subscription was extended. */
    PAID,

    /** The provider refused or the buyer cancelled. */
    FAILED,

    /** Nobody finished it in time. */
    EXPIRED
}
