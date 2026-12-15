package com.platform.backend.modules.billing.presentation.requests.ConfirmPaymentRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The two values the provider puts in the address the buyer comes back to. */
public record ConfirmPaymentRequest(@NotBlank @Size(max = 100) String transactionId,
                                    @NotBlank @Size(max = 50) String clientTransactionId) {}
