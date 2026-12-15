package com.platform.backend.modules.billing.application.iservices;

import com.platform.backend.modules.billing.presentation.requests.ConfirmPaymentRequest.ConfirmPaymentRequest;
import com.platform.backend.modules.billing.presentation.responses.CheckoutResponse.CheckoutResponse;
import com.platform.backend.modules.billing.presentation.responses.PaymentResponse.PaymentResponse;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.domain.pagination.PageResult;

public interface IBillingPaymentsService {

    /** Starts the payment of one Pro period for the caller's organization. */
    CheckoutResponse startCheckout();

    /** Asks the provider about a payment the buyer came back from and, if approved, extends the plan (once). */
    PaymentResponse confirm(ConfirmPaymentRequest request);

    /** The payments of the caller's organization, newest first. */
    PageResult<PaymentResponse> listMine(PageQuery pageQuery);

    /** Marks as expired the checkouts nobody finished; returns how many. */
    int expireAbandonedCheckouts();
}
