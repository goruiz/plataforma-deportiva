package com.platform.backend.modules.billing.domain.models;

/**
 * What a provider needs to start a payment. The amount is in cents; {@code responseUrl} is where the provider sends the
 * buyer back after paying (the admin panel, which then confirms the payment with the backend).
 */
public record CheckoutRequest(int amountCents, String currency, String clientTransactionId, String reference,
                              String responseUrl, String cancellationUrl) {}
