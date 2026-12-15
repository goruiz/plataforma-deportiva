package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IBillingPaymentsService;
import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.application.iservices.ISubscriptionService;
import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.entities.PaymentEntity;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.irepositories.IPaymentRepository;
import com.platform.backend.modules.billing.domain.models.CheckoutRequest;
import com.platform.backend.modules.billing.domain.models.PaymentCheckout;
import com.platform.backend.modules.billing.domain.models.PaymentConfirmation;
import com.platform.backend.modules.billing.domain.providers.PaymentProvider;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import com.platform.backend.modules.billing.presentation.requests.ConfirmPaymentRequest.ConfirmPaymentRequest;
import com.platform.backend.modules.billing.presentation.responses.CheckoutResponse.CheckoutResponse;
import com.platform.backend.modules.billing.presentation.responses.PaymentResponse.PaymentResponse;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.domain.pagination.PageResult;
import com.platform.backend.shared.domain.tenancy.TenantScope;
import com.platform.backend.shared.infraestructure.tenancy.CurrentTenant;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Charging an organization for Pro. The backend never trusts what the buyer's browser says: a payment counts only when
 * the provider itself, asked from here, says it was approved for the amount that was charged.
 */
@Service
@RequiredArgsConstructor
public class BillingPaymentsService implements IBillingPaymentsService {

    private static final Logger log = LoggerFactory.getLogger(BillingPaymentsService.class);

    private static final int FAILURE_REASON_MAX_LENGTH = 300;
    private static final String CANCELLED_QUERY_PARAM = "cancelled";
    private static final String CLIENT_TRANSACTION_QUERY_PARAM = "clientTransactionId";
    private static final String PAYMENT_REFERENCE_PREFIX = "PRO-";

    private final IPaymentRepository paymentRepository;
    private final ISubscriptionService subscriptionService;
    private final IPlanCatalogService planCatalogService;
    private final PaymentProvider paymentProvider;
    private final BillingProperties properties;
    private final PaymentResponseMapper responseMapper;

    /**
     * Not one transaction on purpose: the payment is saved before the provider is called (so it exists when the buyer
     * comes back) and the provider's slow answer never holds a database transaction open.
     */
    @Override
    public CheckoutResponse startCheckout() {
        UUID organizationId = requireCallerOrganization();
        subscriptionService.startTrial(organizationId);
        PaymentEntity payment = paymentRepository.save(newPendingPayment(organizationId));
        try {
            PaymentCheckout checkout = paymentProvider.prepare(checkoutRequestFor(payment));
            payment.setProviderPaymentId(checkout.providerPaymentId());
            paymentRepository.save(payment);
            return new CheckoutResponse(payment.getId(), checkout.checkoutUrl());
        } catch (RuntimeException failure) {
            markFailed(payment, BillingError.PAYMENT_PROVIDER_UNAVAILABLE.name());
            throw failure;
        }
    }

    /** Idempotent: confirming a payment that was already settled answers with its state and changes nothing. */
    @Transactional
    @Override
    public PaymentResponse confirm(ConfirmPaymentRequest request) {
        PaymentEntity payment = paymentRepository.lockByClientTransactionId(request.clientTransactionId())
                .filter(this::isVisibleToCaller)
                .orElseThrow(() -> new EntityNotFoundException("Payment not found"));
        if (isSettled(payment)) {
            return responseMapper.toResponse(payment, null);
        }
        PaymentConfirmation confirmation = paymentProvider.confirm(request.transactionId(), payment.getClientTransactionId());
        if (!confirmation.approved()) {
            payment.setProviderTransactionId(confirmation.providerTransactionId());
            markFailed(payment, confirmation.message());
        } else if (confirmation.amountCents() != payment.getAmountCents()) {
            log.error("Payment {} was approved for {} cents but {} were charged", payment.getId(),
                    confirmation.amountCents(), payment.getAmountCents());
            markFailed(payment, BillingError.PAYMENT_AMOUNT_MISMATCH.name());
        } else {
            markPaid(payment, confirmation);
        }
        return responseMapper.toResponse(payment, null);
    }

    @Transactional(readOnly = true)
    @Override
    public PageResult<PaymentResponse> listMine(PageQuery pageQuery) {
        return paymentRepository.search(requireCallerOrganization(), null, pageQuery)
                .map(payment -> responseMapper.toResponse(payment, null));
    }

    @Transactional
    @Override
    public int expireAbandonedCheckouts() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(properties.pendingExpirationMinutes());
        return paymentRepository.expirePendingCreatedBefore(cutoff);
    }

    private void markPaid(PaymentEntity payment, PaymentConfirmation confirmation) {
        payment.setStatus(PaymentStatus.PAID);
        payment.setProviderTransactionId(confirmation.providerTransactionId());
        payment.setFailureReason(null);
        payment.setPaidAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        paymentRepository.save(payment);
        subscriptionService.addPaidPeriod(payment.getOrganizationId(), payment.getPeriodDays());
    }

    private void markFailed(PaymentEntity payment, String reason) {
        payment.setStatus(PaymentStatus.FAILED);
        payment.setFailureReason(truncate(reason));
        paymentRepository.save(payment);
    }

    /** A payment that is paid or failed is final; a pending or expired one can still be settled by the provider's answer. */
    private boolean isSettled(PaymentEntity payment) {
        return payment.getStatus() == PaymentStatus.PAID || payment.getStatus() == PaymentStatus.FAILED;
    }

    private PaymentEntity newPendingPayment(UUID organizationId) {
        PaymentEntity payment = new PaymentEntity();
        payment.setOrganizationId(organizationId);
        BillingPlanEntity paidPlan = planCatalogService.paidPlan();
        payment.setAmountCents(paidPlan.getPriceCents());
        payment.setCurrency(paidPlan.getCurrency());
        payment.setPeriodDays(paidPlan.getPeriodDays());
        payment.setProvider(paymentProvider.type());
        payment.setStatus(PaymentStatus.PENDING);
        payment.setClientTransactionId(UUID.randomUUID().toString());
        return payment;
    }

    private CheckoutRequest checkoutRequestFor(PaymentEntity payment) {
        String returnUrl = properties.panelUrl() + properties.returnPath();
        String cancellationUrl = UriComponentsBuilder.fromUriString(returnUrl)
                .queryParam(CANCELLED_QUERY_PARAM, true)
                .queryParam(CLIENT_TRANSACTION_QUERY_PARAM, payment.getClientTransactionId())
                .build().toUriString();
        return new CheckoutRequest(payment.getAmountCents(), payment.getCurrency(), payment.getClientTransactionId(),
                PAYMENT_REFERENCE_PREFIX + payment.getOrganizationId(), returnUrl, cancellationUrl);
    }

    private UUID requireCallerOrganization() {
        TenantScope scope = CurrentTenant.scope();
        if (!scope.restricted() || scope.organizationId() == null) {
            throw new IllegalStateException(BillingError.NO_ORGANIZATION.name());
        }
        return scope.organizationId();
    }

    /** An administrator reaches only the payments of their organization; the platform owner reaches all. */
    private boolean isVisibleToCaller(PaymentEntity payment) {
        TenantScope scope = CurrentTenant.scope();
        return scope.isUnrestricted() || payment.getOrganizationId().equals(scope.organizationId());
    }

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= FAILURE_REASON_MAX_LENGTH ? text : text.substring(0, FAILURE_REASON_MAX_LENGTH);
    }
}
