package com.platform.backend.modules.billing.application.iservices;

import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import com.platform.backend.modules.billing.presentation.requests.UpdatePlanRequest.UpdatePlanRequest;
import com.platform.backend.modules.billing.presentation.responses.PlanOfferResponse.PlanOfferResponse;
import com.platform.backend.modules.billing.presentation.responses.PlansCatalogResponse.PlansCatalogResponse;

/** The plans on offer, as the platform owner configured them. */
public interface IPlanCatalogService {

    /** The plans on offer (what each allows, includes and costs) and the trial and grace rules around them. */
    PlansCatalogResponse getCatalog();

    /** What a plan allows and includes. */
    PlanLimits limitsOf(PlanTier tier);

    /** A paid plan, which is what a payment is for (its currency and price). */
    BillingPlanEntity paidPlan(PlanTier tier);

    /** Changes a plan; only the platform owner reaches it. */
    PlanOfferResponse update(PlanTier tier, UpdatePlanRequest request);
}
