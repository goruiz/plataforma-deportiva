package com.platform.backend.modules.billing.application.iservices;

import com.platform.backend.modules.billing.presentation.responses.PaymentResponse.PaymentResponse;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.domain.pagination.PageResult;

public interface IBillingPaymentsService {

    /** The payments of the caller's organization, newest first. */
    PageResult<PaymentResponse> listMine(PageQuery pageQuery);
}
