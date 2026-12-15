package com.platform.backend.modules.billing.application.iservices;

import com.platform.backend.modules.billing.domain.models.SubscriptionAccess;
import com.platform.backend.modules.billing.presentation.responses.MySubscriptionResponse.MySubscriptionResponse;
import com.platform.backend.modules.billing.presentation.responses.PlansCatalogResponse.PlansCatalogResponse;

import java.util.UUID;

public interface ISubscriptionService {

    /** Gives a new organization its trial. Does nothing if it already has a subscription. */
    void startTrial(UUID organizationId);

    /** The plan the organization has at this very moment. */
    SubscriptionAccess accessOf(UUID organizationId);

    /** The plan of the caller's organization; a caller without one (the platform owner) is refused. */
    MySubscriptionResponse getMine();

    /** The plans on offer (what each allows and costs) and the trial and grace rules around them. */
    PlansCatalogResponse getPlansCatalog();

    /** Adds one paid period to what the organization has covered (paying early never loses days). */
    void addPaidPeriod(UUID organizationId, int periodDays);
}
