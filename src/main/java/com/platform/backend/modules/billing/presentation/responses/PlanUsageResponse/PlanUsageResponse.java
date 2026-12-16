package com.platform.backend.modules.billing.presentation.responses.PlanUsageResponse;

import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.billing.domain.models.PlanUsage;

/** How much of a limit the organization uses; {@code limit} is null when the plan has none. */
public record PlanUsageResponse(PlanFeature feature, long used, Integer limit, long lockedCount) {

    public static PlanUsageResponse of(PlanUsage usage) {
        return new PlanUsageResponse(usage.feature(), usage.used(), usage.limit(), usage.lockedCount());
    }
}
