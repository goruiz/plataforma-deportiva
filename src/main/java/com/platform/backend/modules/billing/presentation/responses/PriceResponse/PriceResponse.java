package com.platform.backend.modules.billing.presentation.responses.PriceResponse;

/** What one paid period costs (in cents) and how many days it covers. */
public record PriceResponse(int amountCents, String currency, int periodDays) {}
