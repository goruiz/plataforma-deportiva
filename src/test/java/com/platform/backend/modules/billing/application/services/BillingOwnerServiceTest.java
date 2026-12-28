package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.entities.OrganizationSubscriptionEntity;
import com.platform.backend.modules.billing.domain.entities.PaymentEntity;
import com.platform.backend.modules.billing.domain.enums.AccessOverride;
import com.platform.backend.modules.billing.domain.enums.PaymentProviderType;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BillingOwnerServiceTest {

    private static final int PRICE_CENTS = 1500;
    private static final int PERIOD_DAYS = 30;
    /** What the subscription already covers in the fixture: paid for 30 more days, trial long over. */
    private static final int DAYS_ALREADY_COVERED = 30;

    @Mock private ISubscriptionRepository subscriptionRepository;
    @Mock private IPaymentRepository paymentRepository;
    @Mock private IOrganizationRepository organizationRepository;
    @Mock private IPlanCatalogService planCatalogService;
    @Mock private SubscriptionService subscriptionService;

    private static final int CUSTOM_TEAMS = 900;

    @Test
    void registerManualPayment_whenTheQuotedPlanHasNoTeams_thenRefuseIt() {
        RegisterManualPaymentRequest request = new RegisterManualPaymentRequest(
                "CUSTOM", "TRANSFER", PRICE_CENTS, LocalDate.now().plusDays(60), null, null);

        assertThatThrownBy(() -> service.registerManualPayment(organizationId, request))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BillingError.TEAM_LIMIT_OUT_OF_RANGE.name());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void registerManualPayment_whenTheQuotedPlanIsActivated_thenItsTeamsAreKept() {
        service.registerManualPayment(organizationId, new RegisterManualPaymentRequest(
                "CUSTOM", "TRANSFER", PRICE_CENTS, LocalDate.now().plusDays(60), null, CUSTOM_TEAMS));

        assertThat(subscription.getCoveredPlan()).isEqualTo(PlanTier.CUSTOM);
        assertThat(subscription.getCustomTeamLimit()).isEqualTo(CUSTOM_TEAMS);
    }

    @Test
    void registerManualPayment_whenAnotherPlanIsActivated_thenTheAgreedTeamsAreForgotten() {
        subscription.setCustomTeamLimit(CUSTOM_TEAMS);

        service.registerManualPayment(organizationId, request("TRANSFER", PRICE_CENTS, LocalDate.now().plusDays(60), null));

        assertThat(subscription.getCustomTeamLimit()).isNull();
    }

    private BillingOwnerService service;
    private OrganizationSubscriptionEntity subscription;
    private final UUID organizationId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        SubscriptionAccessCalculator accessCalculator = new SubscriptionAccessCalculator(new BillingProperties(3, null, 3, ""));
        service = new BillingOwnerService(subscriptionRepository, paymentRepository, organizationRepository,
                planCatalogService, subscriptionService, accessCalculator, new PaymentResponseMapper());

        BillingPlanEntity paidPlan = new BillingPlanEntity();
        paidPlan.setCurrency("USD");
        paidPlan.setPriceCents(PRICE_CENTS);
        paidPlan.setPeriodDays(PERIOD_DAYS);
        lenient().when(planCatalogService.paidPlan(any())).thenReturn(paidPlan);

        OrganizationsEntity organization = new OrganizationsEntity();
        organization.setId(organizationId);
        organization.setName("Liga Norte");
        lenient().when(organizationRepository.findActiveById(organizationId)).thenReturn(Optional.of(organization));

        subscription = new OrganizationSubscriptionEntity();
        subscription.setOrganizationId(organizationId);
        subscription.setTrialEndsAt(LocalDateTime.now().minusDays(10));
        subscription.setPaidUntil(LocalDateTime.now().plusDays(DAYS_ALREADY_COVERED));
        subscription.setAccessOverride(AccessOverride.NONE);
        lenient().when(subscriptionService.findOrCreate(organizationId)).thenReturn(subscription);
        lenient().when(subscriptionRepository.lockByOrganizationId(organizationId)).thenReturn(Optional.of(subscription));
        lenient().when(subscriptionRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(paymentRepository.lastPaidAtByOrganization()).thenReturn(Map.of());
    }

    private static RegisterManualPaymentRequest request(String method, Integer amountCents, LocalDate until, String note) {
        return requestForPlan("PRO", method, amountCents, until, note);
    }

    private static RegisterManualPaymentRequest requestForPlan(String plan, String method, Integer amountCents,
                                                               LocalDate until, String note) {
        return new RegisterManualPaymentRequest(plan, method, amountCents, until, note, null);
    }

    private static LocalDate inDays(int days) {
        return LocalDate.now().plusDays(days);
    }

    private PaymentEntity savedPayment() {
        ArgumentCaptor<PaymentEntity> saved = ArgumentCaptor.forClass(PaymentEntity.class);
        verify(paymentRepository).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void registerManualPayment_byTransfer_thenSavesAPaidPaymentAndCoversTheChosenLastDay() {
        LocalDate until = inDays(DAYS_ALREADY_COVERED + PERIOD_DAYS);

        OrganizationSubscriptionResponse response =
                service.registerManualPayment(organizationId, request("TRANSFER", PRICE_CENTS, until, "  Comprobante 4521 "));

        PaymentEntity payment = savedPayment();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(payment.getProvider()).isEqualTo(PaymentProviderType.MANUAL_TRANSFER);
        assertThat(payment.getOrganizationId()).isEqualTo(organizationId);
        assertThat(payment.getAmountCents()).isEqualTo(PRICE_CENTS);
        assertThat(payment.getCurrency()).isEqualTo("USD");
        assertThat(payment.getPeriodDays()).isEqualTo(PERIOD_DAYS);
        assertThat(payment.getPaidAt()).isNotNull();
        assertThat(payment.getNote()).isEqualTo("Comprobante 4521");
        assertThat(payment.getPlanTier()).isEqualTo(PlanTier.PRO);
        assertThat(payment.getClientTransactionId()).isNotBlank();
        // Pro lasts through the whole chosen day: it is covered until midnight, when the next day begins.
        assertThat(subscription.getPaidUntil()).isEqualTo(until.plusDays(1).atStartOfDay());
        assertThat(response.organizationId()).isEqualTo(organizationId);
        assertThat(response.plan()).isEqualTo(PlanTier.PRO);
    }

    @Test
    void registerManualPayment_forAnotherPaidPlan_thenThePaymentAndTheOrganizationTakeThatPlan() {
        LocalDate until = inDays(DAYS_ALREADY_COVERED + PERIOD_DAYS);

        OrganizationSubscriptionResponse response =
                service.registerManualPayment(organizationId, requestForPlan("basic", "TRANSFER", 800, until, null));

        assertThat(savedPayment().getPlanTier()).isEqualTo(PlanTier.BASIC);
        assertThat(subscription.getCoveredPlan()).isEqualTo(PlanTier.BASIC);
        assertThat(response.plan()).isEqualTo(PlanTier.BASIC);
    }

    @Test
    void registerManualPayment_whenOnlyThePlanChanges_thenTheSameLastDayIsAccepted() {
        // An upgrade in the middle of the period: it adds no days, but it is not a mistake.
        LocalDate sameLastDay = subscription.getPaidUntil().toLocalDate();

        service.registerManualPayment(organizationId, requestForPlan("LEAGUE", "TRANSFER", 2000, sameLastDay, null));

        assertThat(subscription.getCoveredPlan()).isEqualTo(PlanTier.LEAGUE);
    }

    @Test
    void registerManualPayment_withTheFreePlanOrAnUnknownOne_thenRefuseIt() {
        LocalDate until = inDays(DAYS_ALREADY_COVERED + 10);
        assertThatThrownBy(() -> service.registerManualPayment(organizationId,
                requestForPlan("FREE", "CASH", PRICE_CENTS, until, null)))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BillingError.INVALID_PLAN.name());
        assertThatThrownBy(() -> service.registerManualPayment(organizationId,
                requestForPlan("GOLD", "CASH", PRICE_CENTS, until, null)))
                .isInstanceOf(FieldValidationException.class);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void registerManualPayment_inCash_thenItIsStoredAsACashPaymentWithoutNote() {
        service.registerManualPayment(organizationId, request("cash", PRICE_CENTS, inDays(DAYS_ALREADY_COVERED + 15), "   "));

        PaymentEntity payment = savedPayment();
        assertThat(payment.getProvider()).isEqualTo(PaymentProviderType.MANUAL_CASH);
        assertThat(payment.getNote()).isNull();
    }

    @Test
    void registerManualPayment_asACourtesy_thenItIsRecordedWithNoAmountAndItsReason() {
        service.registerManualPayment(organizationId,
                request("COURTESY", 0, inDays(DAYS_ALREADY_COVERED + 10), "Liga aliada"));

        PaymentEntity payment = savedPayment();
        assertThat(payment.getProvider()).isEqualTo(PaymentProviderType.MANUAL_COURTESY);
        assertThat(payment.getAmountCents()).isZero();
        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(payment.getNote()).isEqualTo("Liga aliada");
    }

    @Test
    void registerManualPayment_asACourtesyWithoutAReason_thenRefuseIt() {
        assertThatThrownBy(() -> service.registerManualPayment(organizationId,
                request("COURTESY", 0, inDays(DAYS_ALREADY_COVERED + 10), "  ")))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BillingError.NOTE_REQUIRED.name());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void registerManualPayment_asACourtesyWithAnAmount_thenRefuseIt() {
        assertThatThrownBy(() -> service.registerManualPayment(organizationId,
                request("COURTESY", PRICE_CENTS, inDays(DAYS_ALREADY_COVERED + 10), "Liga aliada")))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BillingError.AMOUNT_OUT_OF_RANGE.name());
    }

    @Test
    void registerManualPayment_whenAPlanWasForcedByHand_thenTheForcingIsClearedAndTheDateRules() {
        subscription.setAccessOverride(AccessOverride.FORCE_FREE);
        subscription.setOverrideNote("Impago");
        // The covered date is in the future, but while a plan is forced it is not in effect: the period starts today.
        LocalDate until = inDays(10);

        OrganizationSubscriptionResponse response =
                service.registerManualPayment(organizationId, request("TRANSFER", PRICE_CENTS, until, null));

        assertThat(subscription.getAccessOverride()).isEqualTo(AccessOverride.NONE);
        assertThat(subscription.getOverrideNote()).isNull();
        assertThat(subscription.getPaidUntil()).isEqualTo(until.plusDays(1).atStartOfDay());
        assertThat(response.plan()).isEqualTo(PlanTier.PRO);
    }

    @Test
    void registerManualPayment_withAnUnknownMethod_thenRefuseItAndChangeNothing() {
        assertThatThrownBy(() -> service.registerManualPayment(organizationId,
                request("CHEQUE", PRICE_CENTS, inDays(DAYS_ALREADY_COVERED + 10), null)))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BillingError.INVALID_PAYMENT_METHOD.name());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void registerManualPayment_withAnAmountOutOfRange_thenRefuseIt() {
        LocalDate until = inDays(DAYS_ALREADY_COVERED + 10);
        assertThatThrownBy(() -> service.registerManualPayment(organizationId, request("CASH", 0, until, null)))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BillingError.AMOUNT_OUT_OF_RANGE.name());
        assertThatThrownBy(() -> service.registerManualPayment(organizationId, request("CASH", 1_000_001, until, null)))
                .isInstanceOf(FieldValidationException.class);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void registerManualPayment_withALastDayThatAddsNoDays_thenRefuseIt() {
        // The organization is already covered through DAYS_ALREADY_COVERED from now: that day or an earlier one adds nothing.
        assertThatThrownBy(() -> service.registerManualPayment(organizationId,
                request("CASH", PRICE_CENTS, inDays(DAYS_ALREADY_COVERED - 1), null)))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BillingError.UNTIL_OUT_OF_RANGE.name());
        assertThatThrownBy(() -> service.registerManualPayment(organizationId,
                request("CASH", PRICE_CENTS, LocalDate.now().minusDays(1), null)))
                .isInstanceOf(FieldValidationException.class);
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void registerManualPayment_withALastDayMoreThanTwoYearsAway_thenRefuseIt() {
        assertThatThrownBy(() -> service.registerManualPayment(organizationId,
                request("CASH", PRICE_CENTS, inDays(733), null)))
                .isInstanceOf(FieldValidationException.class)
                .hasMessageContaining(BillingError.UNTIL_OUT_OF_RANGE.name());
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void registerManualPayment_forAnOrganizationThatDoesNotExist_thenItIsNotFound() {
        UUID unknown = UUID.randomUUID();
        when(organizationRepository.findActiveById(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.registerManualPayment(unknown,
                request("CASH", PRICE_CENTS, inDays(DAYS_ALREADY_COVERED + 10), null)))
                .isInstanceOf(EntityNotFoundException.class);
        verify(paymentRepository, never()).save(any());
    }
}
