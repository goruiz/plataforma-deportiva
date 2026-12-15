package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.entities.OrganizationSubscriptionEntity;
import com.platform.backend.modules.billing.domain.entities.PaymentEntity;
import com.platform.backend.modules.billing.domain.enums.AccessOverride;
import com.platform.backend.modules.billing.domain.enums.PaymentProviderType;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.irepositories.IPaymentRepository;
import com.platform.backend.modules.billing.domain.irepositories.ISubscriptionRepository;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import com.platform.backend.modules.billing.presentation.requests.RegisterManualPaymentRequest.RegisterManualPaymentRequest;
import com.platform.backend.modules.billing.presentation.responses.OrganizationSubscriptionResponse.OrganizationSubscriptionResponse;
import com.platform.backend.modules.organizations.domain.entities.OrganizationsEntity;
import com.platform.backend.modules.organizations.domain.irepositories.IOrganizationRepository;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BillingOwnerServiceTest {

    private static final int PRICE_CENTS = 1500;
    private static final int PERIOD_DAYS = 30;

    @Mock private ISubscriptionRepository subscriptionRepository;
    @Mock private IPaymentRepository paymentRepository;
    @Mock private IOrganizationRepository organizationRepository;
    @Mock private IPlanCatalogService planCatalogService;
    @Mock private SubscriptionService subscriptionService;

    private BillingOwnerService service;
    private final UUID organizationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        SubscriptionAccessCalculator accessCalculator = new SubscriptionAccessCalculator(new BillingProperties(3, 3, ""));
        service = new BillingOwnerService(subscriptionRepository, paymentRepository, organizationRepository,
                planCatalogService, subscriptionService, accessCalculator, new PaymentResponseMapper());

        BillingPlanEntity paidPlan = new BillingPlanEntity();
        paidPlan.setCurrency("USD");
        paidPlan.setPriceCents(PRICE_CENTS);
        paidPlan.setPeriodDays(PERIOD_DAYS);
        lenient().when(planCatalogService.paidPlan()).thenReturn(paidPlan);

        OrganizationsEntity organization = new OrganizationsEntity();
        organization.setId(organizationId);
        organization.setName("Liga Norte");
        lenient().when(organizationRepository.findActiveById(organizationId)).thenReturn(Optional.of(organization));

        OrganizationSubscriptionEntity subscription = new OrganizationSubscriptionEntity();
        subscription.setOrganizationId(organizationId);
        subscription.setTrialEndsAt(LocalDateTime.now().minusDays(10));
        subscription.setPaidUntil(LocalDateTime.now().plusDays(PERIOD_DAYS));
        subscription.setAccessOverride(AccessOverride.NONE);
        lenient().when(subscriptionService.findOrCreate(organizationId)).thenReturn(subscription);
        lenient().when(paymentRepository.lastPaidAtByOrganization()).thenReturn(Map.of());
    }

    private static RegisterManualPaymentRequest request(String method, Integer amountCents, Integer days, String note) {
        return new RegisterManualPaymentRequest(method, amountCents, days, note);
    }

    @Test
    void registerManualPayment_byTransfer_thenSavesAPaidPaymentAndAddsItsDays() {
        OrganizationSubscriptionResponse response =
                service.registerManualPayment(organizationId, request("TRANSFER", PRICE_CENTS, PERIOD_DAYS, "  Comprobante 4521 "));

        ArgumentCaptor<PaymentEntity> saved = ArgumentCaptor.forClass(PaymentEntity.class);
        verify(paymentRepository).save(saved.capture());
        PaymentEntity payment = saved.getValue();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(payment.getProvider()).isEqualTo(PaymentProviderType.MANUAL_TRANSFER);
        assertThat(payment.getOrganizationId()).isEqualTo(organizationId);
        assertThat(payment.getAmountCents()).isEqualTo(PRICE_CENTS);
        assertThat(payment.getCurrency()).isEqualTo("USD");
        assertThat(payment.getPeriodDays()).isEqualTo(PERIOD_DAYS);
        assertThat(payment.getPaidAt()).isNotNull();
        assertThat(payment.getNote()).isEqualTo("Comprobante 4521");
        assertThat(payment.getClientTransactionId()).isNotBlank();
        verify(subscriptionService).addPaidPeriod(organizationId, PERIOD_DAYS);
        assertThat(response.organizationId()).isEqualTo(organizationId);
    }

    @Test
    void registerManualPayment_inCash_thenItIsStoredAsACashPaymentWithoutNote() {
        service.registerManualPayment(organizationId, request("cash", PRICE_CENTS, 15, "   "));

        ArgumentCaptor<PaymentEntity> saved = ArgumentCaptor.forClass(PaymentEntity.class);
        verify(paymentRepository).save(saved.capture());
        assertThat(saved.getValue().getProvider()).isEqualTo(PaymentProviderType.MANUAL_CASH);
        assertThat(saved.getValue().getNote()).isNull();
        verify(subscriptionService).addPaidPeriod(organizationId, 15);
    }

    @Test
    void registerManualPayment_withAnUnknownMethod_thenRefuseItAndChangeNothing() {
        assertThatThrownBy(() -> service.registerManualPayment(organizationId, request("CHEQUE", PRICE_CENTS, PERIOD_DAYS, null)))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BillingError.INVALID_PAYMENT_METHOD.name());
        verify(paymentRepository, never()).save(any());
        verify(subscriptionService, never()).addPaidPeriod(any(), anyInt());
    }

    @Test
    void registerManualPayment_withAnAmountOutOfRange_thenRefuseIt() {
        assertThatThrownBy(() -> service.registerManualPayment(organizationId, request("CASH", 0, PERIOD_DAYS, null)))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BillingError.AMOUNT_OUT_OF_RANGE.name());
        assertThatThrownBy(() -> service.registerManualPayment(organizationId, request("CASH", 1_000_001, PERIOD_DAYS, null)))
                .isInstanceOf(FieldValidationException.class);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void registerManualPayment_withDaysOutOfRange_thenRefuseIt() {
        assertThatThrownBy(() -> service.registerManualPayment(organizationId, request("CASH", PRICE_CENTS, 0, null)))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BillingError.PERIOD_OUT_OF_RANGE.name());
        assertThatThrownBy(() -> service.registerManualPayment(organizationId, request("CASH", PRICE_CENTS, 367, null)))
                .isInstanceOf(FieldValidationException.class);
        verify(subscriptionService, never()).addPaidPeriod(any(), anyInt());
    }

    @Test
    void registerManualPayment_forAnOrganizationThatDoesNotExist_thenItIsNotFound() {
        UUID unknown = UUID.randomUUID();
        when(organizationRepository.findActiveById(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registerManualPayment(unknown, request("CASH", PRICE_CENTS, PERIOD_DAYS, null)))
                .isInstanceOf(EntityNotFoundException.class);
        verify(paymentRepository, never()).save(any());
    }
}
