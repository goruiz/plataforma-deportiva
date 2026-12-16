package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IMyPlanService;
import com.platform.backend.modules.billing.application.iservices.IPlanOverageService;
import com.platform.backend.modules.billing.application.iservices.ISubscriptionService;
import com.platform.backend.modules.billing.presentation.responses.MySubscriptionResponse.MySubscriptionResponse;
import com.platform.backend.modules.billing.presentation.responses.PlanUsageResponse.PlanUsageResponse;
import com.platform.backend.shared.infraestructure.security.CurrentCaller;
import com.platform.backend.shared.infraestructure.tenancy.CurrentTenant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MyPlanService implements IMyPlanService {

    private final ISubscriptionService subscriptionService;
    private final IPlanOverageService planOverageService;

    @Override
    public MySubscriptionResponse getMine() {
        MySubscriptionResponse subscription = subscriptionService.getMine();
        UUID organizationId = CurrentTenant.scope().organizationId();
        List<PlanUsageResponse> usage = planOverageService.usageOf(organizationId).stream()
                .map(PlanUsageResponse::of)
                .toList();
        boolean callerLocked = planOverageService.isAdministratorLocked(CurrentCaller.require().getId(), organizationId);
        return subscription.withUsage(usage, callerLocked);
    }
}
