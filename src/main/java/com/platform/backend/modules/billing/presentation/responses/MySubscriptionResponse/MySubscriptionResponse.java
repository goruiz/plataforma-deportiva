package com.platform.backend.modules.billing.presentation.responses.MySubscriptionResponse;

import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.enums.SubscriptionState;
import com.platform.backend.modules.billing.presentation.responses.PlanLimitsResponse.PlanLimitsResponse;
import com.platform.backend.modules.billing.presentation.responses.PriceResponse.PriceResponse;

import java.time.LocalDateTime;

/**
 * The plan of the caller's organization right now. {@code daysLeft} counts the days until the covered date (0 once it
 * passed, even if the grace days still keep Pro); {@code limits} are the ones in force today. {@code paymentInstructions}
 * is how to pay the platform owner by hand (null when none was configured).
 */
public record MySubscriptionResponse(PlanTier plan, SubscriptionState state, LocalDateTime trialEndsAt,
                                     LocalDateTime paidUntil, LocalDateTime coveredUntil, LocalDateTime graceEndsAt,
                                     long daysLeft, PlanLimitsResponse limits, PriceResponse price,
                                     String paymentInstructions) {}
