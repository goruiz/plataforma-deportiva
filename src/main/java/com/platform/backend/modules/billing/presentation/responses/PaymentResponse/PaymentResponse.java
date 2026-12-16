package com.platform.backend.modules.billing.presentation.responses.PaymentResponse;

import com.platform.backend.modules.billing.domain.enums.PaymentProviderType;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.modules.billing.domain.enums.PlanTier;

import java.time.LocalDateTime;
import java.util.UUID;

/** {@code organizationName} is filled only for the platform owner, who reads the payments of every organization. */
public record PaymentResponse(UUID id, UUID organizationId, String organizationName, int amountCents, String currency,
                              int periodDays, PaymentStatus status, PaymentProviderType provider,
                              String clientTransactionId, String failureReason, String note, PlanTier plan, LocalDateTime paidAt,
                              LocalDateTime createdAt) {}
