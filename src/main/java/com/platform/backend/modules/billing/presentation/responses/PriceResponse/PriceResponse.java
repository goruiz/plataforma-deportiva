package com.platform.backend.modules.billing.presentation.responses.PriceResponse;

import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.presentation.responses.TermPriceResponse.TermPriceResponse;

import java.util.List;

/**
 * What a paid plan costs: one usual period (in cents, covering {@code periodDays}) and, for each longer term the owner
 * priced, what the whole term costs. A term that is not listed has no special price.
 */
public record PriceResponse(int amountCents, String currency, int periodDays, List<TermPriceResponse> termPrices) {

    public static PriceResponse of(BillingPlanEntity plan) {
        List<TermPriceResponse> termPrices = plan.getTermPrices().entrySet().stream()
                .sorted(java.util.Map.Entry.comparingByKey())
                .map(entry -> new TermPriceResponse(entry.getKey(), entry.getKey().months(), entry.getValue()))
                .toList();
        return new PriceResponse(plan.getPriceCents(), plan.getCurrency(), plan.getPeriodDays(), termPrices);
    }
}
