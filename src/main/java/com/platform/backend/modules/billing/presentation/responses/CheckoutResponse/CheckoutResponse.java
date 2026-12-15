package com.platform.backend.modules.billing.presentation.responses.CheckoutResponse;

import java.util.UUID;

/** Where to send the buyer to pay: the client opens {@code checkoutUrl} in the browser (never in an iframe). */
public record CheckoutResponse(UUID paymentId, String checkoutUrl) {}
