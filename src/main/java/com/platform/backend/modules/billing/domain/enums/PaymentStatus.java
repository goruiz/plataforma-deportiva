package com.platform.backend.modules.billing.domain.enums;

public enum PaymentStatus {

    /** The buyer was sent to the checkout and has not come back yet. */
    PENDING,

    /** The provider approved it and the subscription was extended. */
    PAID,

    /** The provider refused or the buyer cancelled. */
    FAILED,

    /** Nobody finished it in time. */
    EXPIRED
}
