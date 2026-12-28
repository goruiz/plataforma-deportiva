package com.platform.backend.modules.billing.presentation.responses.PriceResponse;

import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.enums.BillingTerm;
import com.platform.backend.modules.billing.presentation.responses.TermPriceResponse.TermPriceResponse;

import java.util.Arrays;
import java.util.List;

/**
 * What a paid plan costs: one usual period (in cents, covering {@code periodDays}) and what each longer term costs as a whole.
 */
public record PriceResponse(int amountCents, String currency, int periodDays, List<TermPriceResponse> termPrices) {

    public static PriceResponse of(BillingPlanEntity plan) {
        List<TermPriceResponse> termPrices = Arrays.stream(BillingTerm.values())
                .map(term -> TermPriceResponse.of(term, plan.termPriceOf(term)))
                .toList();
        return new PriceResponse(plan.getPriceCents(), plan.getCurrency(), plan.getPeriodDays(), termPrices);
    }
}
