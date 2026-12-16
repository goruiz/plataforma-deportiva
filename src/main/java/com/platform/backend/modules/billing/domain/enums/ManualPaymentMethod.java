package com.platform.backend.modules.billing.domain.enums;

/**
 * The ways the platform owner activates Pro by hand, each one the {@link PaymentProviderType} it is stored as: the
 * organizer paid by transfer or in cash, or the owner gives the period as a courtesy (no money, but it stays in the
 * history so every Pro period has its record).
 */
public enum ManualPaymentMethod {
    TRANSFER(PaymentProviderType.MANUAL_TRANSFER),
    CASH(PaymentProviderType.MANUAL_CASH),
    COURTESY(PaymentProviderType.MANUAL_COURTESY);

    private final PaymentProviderType providerType;

    ManualPaymentMethod(PaymentProviderType providerType) {
        this.providerType = providerType;
    }

    public PaymentProviderType providerType() {
        return providerType;
    }

    /** A courtesy moves no money, so its amount is zero; every other method needs a positive one. */
    public boolean isFree() {
        return this == COURTESY;
    }
}
