package com.platform.backend.modules.billing.domain.enums;

/** Who processed a payment. SIMULATED charges nothing: it lets the whole flow run in development. */
public enum PaymentProviderType {
    SIMULATED,
    PAYPHONE
}
