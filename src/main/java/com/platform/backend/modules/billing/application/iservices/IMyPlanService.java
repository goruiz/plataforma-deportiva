package com.platform.backend.modules.billing.application.iservices;

import com.platform.backend.modules.billing.presentation.responses.MySubscriptionResponse.MySubscriptionResponse;

/** The caller's plan together with how much of it their organization uses and what the plan leaves locked. */
public interface IMyPlanService {

    MySubscriptionResponse getMine();
}
