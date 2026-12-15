package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.application.iservices.ISubscriptionService;
import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.entities.PaymentEntity;
import com.platform.backend.modules.billing.domain.enums.PaymentProviderType;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.irepositories.IPaymentRepository;
import com.platform.backend.modules.billing.domain.models.PaymentCheckout;
import com.platform.backend.modules.billing.domain.models.PaymentConfirmation;
import com.platform.backend.modules.billing.domain.providers.PaymentProvider;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import com.platform.backend.modules.billing.presentation.requests.ConfirmPaymentRequest.ConfirmPaymentRequest;
import com.platform.backend.modules.billing.presentation.responses.CheckoutResponse.CheckoutResponse;
import com.platform.backend.modules.billing.presentation.responses.PaymentResponse.PaymentResponse;
import com.platform.backend.shared.domain.tenancy.TenantPrincipal;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BillingPaymentsServiceTest {

    private static final int PRICE_CENTS = 1500;
    private static final int PERIOD_DAYS = 30;
    private static final String CLIENT_TX = "client-tx-1";
    private static final String PROVIDER_TX = "98765";

    @Mock private IPaymentRepository paymentRepository;
    @Mock private ISubscriptionService subscriptionService;
    @Mock private IPlanCatalogService planCatalogService;
    @Mock private PaymentProvider paymentProvider;

    private BillingPaymentsService service;
    private final UUID organizationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        BillingProperties properties = new BillingProperties(3, 3, 15,
                "http://panel", "/my-plan/payment-result", "simulated", new BillingProperties.Payphone("http://x", "", ""));
        BillingPlanEntity paidPlan = new BillingPlanEntity();
        paidPlan.setTier(PlanTier.PRO);
        paidPlan.setPriceCents(PRICE_CENTS);
        paidPlan.setCurrency("USD");
        paidPlan.setPeriodDays(PERIOD_DAYS);
        lenient().when(planCatalogService.paidPlan()).thenReturn(paidPlan);
        service = new BillingPaymentsService(paymentRepository, subscriptionService, planCatalogService, paymentProvider,
                properties, new PaymentResponseMapper());
    }

    @AfterEach
    void clearCaller() {
        SecurityContextHolder.clearContext();
    }

    private void callerIsAdministratorOf(UUID callerOrganizationId) {
        TenantPrincipal principal = new TenantPrincipal() {
            @Override public UUID getOrganizationId() { return callerOrganizationId; }
            @Override public boolean isPlatformOwner() { return false; }
            @Override public boolean isAdministrator() { return true; }
            @Override public String getEmail() { return "admin@liga.test"; }
        };
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
    }

    private PaymentEntity pendingPayment() {
        PaymentEntity payment = new PaymentEntity();
        payment.setId(UUID.randomUUID());
        payment.setOrganizationId(organizationId);
        payment.setAmountCents(PRICE_CENTS);
        payment.setCurrency("USD");
        payment.setPeriodDays(PERIOD_DAYS);
        payment.setProvider(PaymentProviderType.SIMULATED);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setClientTransactionId(CLIENT_TX);
        return payment;
    }

    private void givenThePaymentIsStored(PaymentEntity payment) {
        when(paymentRepository.lockByClientTransactionId(CLIENT_TX)).thenReturn(Optional.of(payment));
    }

    private static ConfirmPaymentRequest confirmRequest() {
        return new ConfirmPaymentRequest(PROVIDER_TX, CLIENT_TX);
    }

    // ─── startCheckout ──────────────────────────────────────────────────────────

    @Test
    void startCheckout_thenSavesAPendingPaymentOfTheConfiguredPriceAndReturnsTheCheckoutAddress() {
        callerIsAdministratorOf(organizationId);
        when(paymentRepository.save(any())).thenAnswer(invocation -> {
            PaymentEntity saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(UUID.randomUUID());
            }
            return saved;
        });
        when(paymentProvider.type()).thenReturn(PaymentProviderType.SIMULATED);
        when(paymentProvider.prepare(any())).thenReturn(new PaymentCheckout("PAY-1", "http://pay.test/checkout"));

        CheckoutResponse response = service.startCheckout();

        assertThat(response.checkoutUrl()).isEqualTo("http://pay.test/checkout");
        ArgumentCaptor<PaymentEntity> saved = ArgumentCaptor.forClass(PaymentEntity.class);
        verify(paymentRepository, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        PaymentEntity payment = saved.getValue();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(payment.getAmountCents()).isEqualTo(PRICE_CENTS);
        assertThat(payment.getOrganizationId()).isEqualTo(organizationId);
        assertThat(payment.getProviderPaymentId()).isEqualTo("PAY-1");
    }

    @Test
    void startCheckout_whenTheProviderFails_thenThePaymentIsMarkedFailedAndTheErrorPropagates() {
        callerIsAdministratorOf(organizationId);
        when(paymentRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(paymentProvider.type()).thenReturn(PaymentProviderType.PAYPHONE);
        when(paymentProvider.prepare(any()))
                .thenThrow(new IllegalStateException(BillingError.PAYMENT_PROVIDER_UNAVAILABLE.name()));

        assertThatThrownBy(() -> service.startCheckout()).isInstanceOf(IllegalStateException.class);

        ArgumentCaptor<PaymentEntity> saved = ArgumentCaptor.forClass(PaymentEntity.class);
        verify(paymentRepository, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void startCheckout_whenTheCallerHasNoOrganization_thenRefuseIt() {
        assertThatThrownBy(() -> service.startCheckout())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(BillingError.NO_ORGANIZATION.name());
        verify(paymentProvider, never()).prepare(any());
    }

    // ─── confirm ────────────────────────────────────────────────────────────────

    @Test
    void confirm_whenTheProviderApprovesTheChargedAmount_thenMarkPaidAndAddOnePeriod() {
        callerIsAdministratorOf(organizationId);
        PaymentEntity payment = pendingPayment();
        givenThePaymentIsStored(payment);
        when(paymentProvider.confirm(PROVIDER_TX, CLIENT_TX))
                .thenReturn(new PaymentConfirmation(true, PRICE_CENTS, "TX-OK", null));

        PaymentResponse response = service.confirm(confirmRequest());

        assertThat(response.status()).isEqualTo(PaymentStatus.PAID);
        assertThat(payment.getPaidAt()).isNotNull();
        verify(subscriptionService).addPaidPeriod(organizationId, PERIOD_DAYS);
    }

    @Test
    void confirm_whenAlreadyPaid_thenItIsIdempotentAndDoesNotAddAnotherPeriod() {
        callerIsAdministratorOf(organizationId);
        PaymentEntity payment = pendingPayment();
        payment.setStatus(PaymentStatus.PAID);
        givenThePaymentIsStored(payment);

        PaymentResponse response = service.confirm(confirmRequest());

        assertThat(response.status()).isEqualTo(PaymentStatus.PAID);
        verify(paymentProvider, never()).confirm(anyString(), anyString());
        verify(subscriptionService, never()).addPaidPeriod(any(), anyInt());
    }

    @Test
    void confirm_whenTheProviderApprovedADifferentAmount_thenItDoesNotCountAsPaid() {
        callerIsAdministratorOf(organizationId);
        PaymentEntity payment = pendingPayment();
        givenThePaymentIsStored(payment);
        when(paymentProvider.confirm(PROVIDER_TX, CLIENT_TX))
                .thenReturn(new PaymentConfirmation(true, PRICE_CENTS - 100, "TX-LOW", null));

        PaymentResponse response = service.confirm(confirmRequest());

        assertThat(response.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(response.failureReason()).isEqualTo(BillingError.PAYMENT_AMOUNT_MISMATCH.name());
        verify(subscriptionService, never()).addPaidPeriod(any(), anyInt());
    }

    @Test
    void confirm_whenTheProviderDoesNotApprove_thenMarkFailedWithItsReason() {
        callerIsAdministratorOf(organizationId);
        PaymentEntity payment = pendingPayment();
        givenThePaymentIsStored(payment);
        when(paymentProvider.confirm(PROVIDER_TX, CLIENT_TX))
                .thenReturn(new PaymentConfirmation(false, 0, "TX-NO", "Fondos insuficientes"));

        PaymentResponse response = service.confirm(confirmRequest());

        assertThat(response.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(response.failureReason()).isEqualTo("Fondos insuficientes");
        verify(subscriptionService, never()).addPaidPeriod(any(), anyInt());
    }

    @Test
    void confirm_whenThePaymentIsOfAnotherOrganization_thenItIsNotFound() {
        callerIsAdministratorOf(UUID.randomUUID());
        givenThePaymentIsStored(pendingPayment());

        assertThatThrownBy(() -> service.confirm(confirmRequest())).isInstanceOf(EntityNotFoundException.class);
        verify(paymentProvider, never()).confirm(eq(PROVIDER_TX), anyString());
    }

    @Test
    void confirm_whenAnExpiredCheckoutIsApprovedLate_thenItIsStillAppliedBecauseTheProviderHasTheLastWord() {
        callerIsAdministratorOf(organizationId);
        PaymentEntity payment = pendingPayment();
        payment.setStatus(PaymentStatus.EXPIRED);
        givenThePaymentIsStored(payment);
        when(paymentProvider.confirm(PROVIDER_TX, CLIENT_TX))
                .thenReturn(new PaymentConfirmation(true, PRICE_CENTS, "TX-LATE", null));

        assertThat(service.confirm(confirmRequest()).status()).isEqualTo(PaymentStatus.PAID);
        verify(subscriptionService).addPaidPeriod(organizationId, PERIOD_DAYS);
    }
}
