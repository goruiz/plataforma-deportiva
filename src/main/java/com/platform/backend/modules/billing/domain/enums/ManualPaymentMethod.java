package com.platform.backend.modules.billing.domain.enums;

/** The ways an organizer can pay the platform owner by hand, each one the {@link PaymentProviderType} it is stored as. */
public enum ManualPaymentMethod {
    TRANSFER(PaymentProviderType.MANUAL_TRANSFER),
    CASH(PaymentProviderType.MANUAL_CASH);

    private final PaymentProviderType providerType;

    ManualPaymentMethod(PaymentProviderType providerType) {
        this.providerType = providerType;
    }

    public PaymentProviderType providerType() {
        return providerType;
    }
}
