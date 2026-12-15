package com.platform.backend.modules.billing.presentation.requests.SetAccessOverrideRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code mode} is an {@code AccessOverride}; the note is required to force a plan and ignored to go back to NONE. */
public record SetAccessOverrideRequest(@NotBlank String mode, @Size(max = 500) String note) {}
