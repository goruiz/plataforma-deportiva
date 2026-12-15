package com.platform.backend.modules.billing.infrastructure.scheduling;

import com.platform.backend.modules.billing.application.iservices.IBillingPaymentsService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Marks as expired the checkouts nobody finished, so the owner's list of payments does not fill with "pending" ones.
 * It only tidies: the plan itself never depends on a job, it is worked out from its dates at every request.
 */
@Component
@RequiredArgsConstructor
public class AbandonedCheckoutsJob {

    private static final Logger log = LoggerFactory.getLogger(AbandonedCheckoutsJob.class);

    private final IBillingPaymentsService paymentsService;

    @Scheduled(fixedDelayString = "${app.billing.expiry-job-interval-ms:300000}")
    public void expireAbandonedCheckouts() {
        int expired = paymentsService.expireAbandonedCheckouts();
        if (expired > 0) {
            log.info("Marked {} abandoned checkout(s) as expired", expired);
        }
    }
}
