package com.platform.backend.modules.billing.presentation.requests.TermPriceRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** The price of one term of a paid plan: the name of a {@code BillingTerm} and what the whole term costs, in cents. */
public record TermPriceRequest(@NotBlank String term, @NotNull Integer priceCents) {}
