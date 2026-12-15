package com.platform.backend.modules.billing.presentation.responses.PlansCatalogResponse;

import com.platform.backend.modules.billing.presentation.responses.PlanOfferResponse.PlanOfferResponse;

import java.util.List;

/** The plans on offer and the rules around them: the trial every new organization gets and the days of grace after expiry. */
public record PlansCatalogResponse(int trialMonths, int graceDays, List<PlanOfferResponse> plans) {}
