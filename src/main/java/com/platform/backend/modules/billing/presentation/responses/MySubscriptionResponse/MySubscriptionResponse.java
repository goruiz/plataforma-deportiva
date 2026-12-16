package com.platform.backend.modules.billing.presentation.responses.MySubscriptionResponse;

import com.platform.backend.modules.billing.domain.enums.PlanCapability;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.enums.SubscriptionState;
import com.platform.backend.modules.billing.presentation.responses.PlanLimitEntryResponse.PlanLimitEntryResponse;
import com.platform.backend.modules.billing.presentation.responses.PriceResponse.PriceResponse;

import java.time.LocalDateTime;
import java.util.List;

/**
 * The plan of the caller's organization right now. {@code daysLeft} counts the days until the covered date (0 once it
 * passed, even if the grace days still keep the plan); {@code limits} and {@code capabilities} are the ones in force today
 * ({@code limits} lists only the plan's limits: the rest are unlimited); {@code price} is the one of the plan in force
 * (null on Free). {@code paymentInstructions} is how to pay the platform owner by hand (null when none was configured).
 */
public record MySubscriptionResponse(PlanTier plan, SubscriptionState state, LocalDateTime trialEndsAt,
                                     LocalDateTime paidUntil, LocalDateTime coveredUntil, LocalDateTime graceEndsAt,
                                     long daysLeft, List<PlanLimitEntryResponse> limits,
                                     List<PlanCapability> capabilities, PriceResponse price,
                                     String paymentInstructions) {}
