package com.platform.backend.modules.billing.presentation.responses.PlanOfferResponse;

import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.presentation.responses.PlanLimitsResponse.PlanLimitsResponse;
import com.platform.backend.modules.billing.presentation.responses.PriceResponse.PriceResponse;

/** One plan as offered to organizers: what it allows and what it costs ({@code price} is null for the free plan). */
public record PlanOfferResponse(PlanTier plan, PlanLimitsResponse limits, PriceResponse price) {}
