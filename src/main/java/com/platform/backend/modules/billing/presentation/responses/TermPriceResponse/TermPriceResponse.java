package com.platform.backend.modules.billing.presentation.responses.TermPriceResponse;

import com.platform.backend.modules.billing.domain.enums.BillingTerm;
import com.platform.backend.modules.billing.domain.models.TermPrice;

/** What a whole term of a paid plan costs (in cents), the months it covers and the discount it was calculated with. */
public record TermPriceResponse(BillingTerm term, int months, int amountCents, int discountPercent) {

    public static TermPriceResponse of(BillingTerm term, TermPrice price) {
        return new TermPriceResponse(term, term.months(), price.priceCents(), price.discountPercent());
    }
}
