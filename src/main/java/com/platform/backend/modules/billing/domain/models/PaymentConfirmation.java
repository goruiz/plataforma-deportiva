package com.platform.backend.modules.billing.domain.models;

/** What the provider says about a payment, asked after the buyer came back. */
public record PaymentConfirmation(boolean approved, int amountCents, String providerTransactionId, String message) {}
