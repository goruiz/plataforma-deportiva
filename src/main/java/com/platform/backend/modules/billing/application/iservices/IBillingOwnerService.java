package com.platform.backend.modules.billing.application.iservices;

import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.modules.billing.presentation.requests.AdjustCoverageRequest.AdjustCoverageRequest;
import com.platform.backend.modules.billing.presentation.requests.RegisterManualPaymentRequest.RegisterManualPaymentRequest;
import com.platform.backend.modules.billing.presentation.requests.SetAccessOverrideRequest.SetAccessOverrideRequest;
import com.platform.backend.modules.billing.presentation.responses.OrganizationSubscriptionResponse.OrganizationSubscriptionResponse;
import com.platform.backend.modules.billing.presentation.responses.PaymentResponse.PaymentResponse;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.domain.pagination.PageResult;

import java.util.List;
import java.util.UUID;

/** What only the platform owner does: see every organization's plan and payments and change a plan by hand. */
public interface IBillingOwnerService {

    List<OrganizationSubscriptionResponse> listSubscriptions();

    PageResult<PaymentResponse> listPayments(UUID organizationId, PaymentStatus status, PageQuery pageQuery);

    /** Forces Pro or Free on an organization, or goes back to what its dates say. */
    OrganizationSubscriptionResponse setAccessOverride(UUID organizationId, SetAccessOverrideRequest request);

    /** Gives or takes away days of coverage. */
    OrganizationSubscriptionResponse adjustCoverage(UUID organizationId, AdjustCoverageRequest request);

    /** Activates Pro until the chosen last day: a payment received by hand (transfer or cash) or a courtesy, always recorded. */
    OrganizationSubscriptionResponse registerManualPayment(UUID organizationId, RegisterManualPaymentRequest request);
}
