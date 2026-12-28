package com.platform.backend.modules.billing.presentation.responses.OrganizationSubscriptionResponse;

import com.platform.backend.modules.billing.domain.enums.AccessOverride;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.enums.SubscriptionState;

import java.time.LocalDateTime;
import java.util.UUID;

/** One row of the platform owner's overview: an organization, its plan and what is forced on it. */
public record OrganizationSubscriptionResponse(UUID organizationId, String organizationName, PlanTier plan,
                                               SubscriptionState state, LocalDateTime trialEndsAt,
                                               LocalDateTime paidUntil, LocalDateTime coveredUntil,
                                               LocalDateTime graceEndsAt, AccessOverride accessOverride,
                                               String overrideNote, LocalDateTime lastPaidAt,
                                               Integer customTeamLimit) {}
