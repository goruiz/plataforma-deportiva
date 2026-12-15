package com.platform.backend.modules.billing.domain.models;

/** Where the buyer goes to pay, and the id the provider gave to that payment. */
public record PaymentCheckout(String providerPaymentId, String checkoutUrl) {}
