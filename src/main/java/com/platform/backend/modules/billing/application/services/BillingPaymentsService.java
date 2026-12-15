package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IBillingPaymentsService;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.irepositories.IPaymentRepository;
import com.platform.backend.modules.billing.presentation.responses.PaymentResponse.PaymentResponse;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.domain.pagination.PageResult;
import com.platform.backend.shared.domain.tenancy.TenantScope;
import com.platform.backend.shared.infraestructure.tenancy.CurrentTenant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** What an organizer reads of their own payments. Registering one is the platform owner's job ({@code BillingOwnerService}). */
@Service
@RequiredArgsConstructor
public class BillingPaymentsService implements IBillingPaymentsService {

    private final IPaymentRepository paymentRepository;
    private final PaymentResponseMapper responseMapper;

    @Transactional(readOnly = true)
    @Override
    public PageResult<PaymentResponse> listMine(PageQuery pageQuery) {
        return paymentRepository.search(requireCallerOrganization(), null, pageQuery)
                .map(payment -> responseMapper.toResponse(payment, null));
    }

    private UUID requireCallerOrganization() {
        TenantScope scope = CurrentTenant.scope();
        if (!scope.restricted() || scope.organizationId() == null) {
            throw new IllegalStateException(BillingError.NO_ORGANIZATION.name());
        }
        return scope.organizationId();
    }
}
