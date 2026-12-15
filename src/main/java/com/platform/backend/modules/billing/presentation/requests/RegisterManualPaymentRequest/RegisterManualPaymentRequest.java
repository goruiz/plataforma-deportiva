package com.platform.backend.modules.billing.presentation.requests.RegisterManualPaymentRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A payment the platform owner received by hand. {@code method} is {@code TRANSFER} or {@code CASH}; {@code amountCents}
 * is what was received and {@code days} how many days of Pro it pays; the note is the receipt number or any detail.
 */
public record RegisterManualPaymentRequest(@NotBlank String method, @NotNull Integer amountCents,
                                           @NotNull Integer days, @Size(max = 300) String note) {}
