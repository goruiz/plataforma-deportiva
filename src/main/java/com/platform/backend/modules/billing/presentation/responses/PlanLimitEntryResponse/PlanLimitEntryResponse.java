package com.platform.backend.modules.billing.presentation.responses.PlanLimitEntryResponse;

import com.platform.backend.modules.billing.domain.enums.PlanFeature;

/** One limit of a plan. */
public record PlanLimitEntryResponse(PlanFeature feature, int value) {}
