package com.platform.backend.modules.billing.presentation.requests.RegisterManualPaymentRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Activates a paid plan on an organization by hand. {@code plan} is the paid plan bought (a {@code PlanTier} other than
 * Free); {@code method} is {@code TRANSFER}, {@code CASH} or {@code COURTESY}; {@code amountCents} is what was received (0 for a
 * courtesy); {@code teamLimit} is the teams agreed (required for the quoted plan, ignored otherwise); {@code until} is the last day of the plan (it goes back to Free by itself the day after); the note is the receipt number or any detail, and it is required for a courtesy.
 */
public record RegisterManualPaymentRequest(@NotBlank String plan, @NotBlank String method, @NotNull Integer amountCents,
                                           @NotNull LocalDate until, @Size(max = 300) String note,
                                           Integer teamLimit) {}
