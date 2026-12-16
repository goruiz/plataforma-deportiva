package com.platform.backend.modules.billing.domain.enums;

/**
 * Who processed a payment. Today the platform owner collects by hand (a transfer or cash) and registers the payment, or
 * gives a courtesy (Pro without charge, still recorded). {@code SIMULATED} and {@code PAYPHONE} belong to the automatic
 * checkout that was removed until a payment gateway is contracted: nothing creates them any more, but they stay so the
 * payments already stored still load.
 */
public enum PaymentProviderType {
    MANUAL_TRANSFER,
    MANUAL_CASH,
    MANUAL_COURTESY,
    SIMULATED,
    PAYPHONE
}
