package com.platform.backend.modules.billing.presentation.requests.PlanLimitRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** One limit the plan has: the name of a {@code PlanFeature} and its value. A limit that is not listed is unlimited. */
public record PlanLimitRequest(@NotBlank String feature, @NotNull Integer value) {}
