package com.platform.backend.modules.billing.presentation.responses.PlanOfferResponse;

import com.platform.backend.modules.billing.domain.enums.PlanCapability;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.presentation.responses.PlanLimitEntryResponse.PlanLimitEntryResponse;
import com.platform.backend.modules.billing.presentation.responses.PriceResponse.PriceResponse;

import java.util.List;

/**
 * One plan as offered to organizers. {@code name} and {@code description} are what the owner wrote (null = the client's
 * default text); {@code limits} lists only the limits it has (the rest are unlimited); {@code capabilities} are the ones it
 * includes; {@code price} is null for the free plan.
 */
public record PlanOfferResponse(PlanTier plan, String name, String description, List<PlanLimitEntryResponse> limits,
                                List<PlanCapability> capabilities, PriceResponse price) {}
