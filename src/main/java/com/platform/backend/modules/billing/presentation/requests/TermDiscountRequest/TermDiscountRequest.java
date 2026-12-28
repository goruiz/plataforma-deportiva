package com.platform.backend.modules.billing.presentation.requests.TermDiscountRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** The discount of one term of a paid plan: the name of a {@code BillingTerm} and the percent off the monthly price. */
public record TermDiscountRequest(@NotBlank String term, @NotNull Integer discountPercent) {}
