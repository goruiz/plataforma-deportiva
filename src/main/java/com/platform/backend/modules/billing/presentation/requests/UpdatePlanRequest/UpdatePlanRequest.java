package com.platform.backend.modules.billing.presentation.requests.UpdatePlanRequest;

import com.platform.backend.modules.billing.presentation.requests.PlanLimitRequest.PlanLimitRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * What the platform owner sets on a plan. A blank name or description goes back to the default text. The price, currency
 * and period only apply to the paid plan (the free plan costs nothing); {@code limits} replaces all of the plan's limits.
 */
public record UpdatePlanRequest(@Size(max = 100) String name, @Size(max = 500) String description, Integer priceCents,
                                @Size(max = 3) String currency, Integer periodDays,
                                @NotNull List<@Valid @NotNull PlanLimitRequest> limits) {}
