package com.platform.backend.modules.billing.presentation.requests.UpdatePlanRequest;

import com.platform.backend.modules.billing.presentation.requests.PlanLimitRequest.PlanLimitRequest;
import com.platform.backend.modules.billing.presentation.requests.TermPriceRequest.TermPriceRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * What the platform owner sets on a plan. A blank name or description goes back to the default text. The price, currency
 * and period only apply to a paid plan (the free plan costs nothing); {@code limits} replaces all of the plan's limits and
 * {@code capabilities} (names of {@code PlanCapability}) all of the ones it includes. {@code termPrices} replaces the
 * prices of the longer terms (a term left out has no special price); null leaves them as they are.
 */
public record UpdatePlanRequest(@Size(max = 100) String name, @Size(max = 500) String description, Integer priceCents,
                                @Size(max = 3) String currency, Integer periodDays,
                                @NotNull List<@Valid @NotNull PlanLimitRequest> limits,
                                @NotNull List<@NotNull String> capabilities,
                                List<@Valid @NotNull TermPriceRequest> termPrices) {

    /** A request without term prices, which keeps the ones the plan has. */
    public UpdatePlanRequest(String name, String description, Integer priceCents, String currency, Integer periodDays,
                             List<PlanLimitRequest> limits, List<String> capabilities) {
        this(name, description, priceCents, currency, periodDays, limits, capabilities, null);
    }
}
