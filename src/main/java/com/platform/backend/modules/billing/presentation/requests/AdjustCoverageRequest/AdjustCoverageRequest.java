package com.platform.backend.modules.billing.presentation.requests.AdjustCoverageRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Days to give (positive) or take away (negative) from what an organization has covered, and why. */
public record AdjustCoverageRequest(@NotNull Integer days, @NotBlank @Size(max = 500) String note) {}
