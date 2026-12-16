package com.platform.backend.modules.billing.presentation.responses.TermPriceResponse;

import com.platform.backend.modules.billing.domain.enums.BillingTerm;

/** What a whole term of a paid plan costs (in cents) and how many calendar months it covers. */
public record TermPriceResponse(BillingTerm term, int months, int amountCents) {}
