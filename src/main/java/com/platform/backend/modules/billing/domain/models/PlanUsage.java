package com.platform.backend.modules.billing.domain.models;

import com.platform.backend.modules.billing.domain.enums.PlanFeature;

/**
 * How much of a limit an organization uses. {@code limit} is null when the plan has none; {@code lockedCount} is how
 * many of the organization's items are over the limit and therefore locked (always 0 without a limit).
 */
public record PlanUsage(PlanFeature feature, long used, Integer limit, long lockedCount) {}
