package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.irepositories.IPlanRepository;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import com.platform.backend.modules.billing.presentation.requests.PlanLimitRequest.PlanLimitRequest;
import com.platform.backend.modules.billing.presentation.requests.UpdatePlanRequest.UpdatePlanRequest;
import com.platform.backend.modules.billing.presentation.responses.PlanOfferResponse.PlanOfferResponse;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.EnumMap;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlanCatalogServiceTest {

    @Mock private IPlanRepository planRepository;

    private PlanCatalogService service;
    private BillingPlanEntity freePlan;
    private BillingPlanEntity proPlan;

    @BeforeEach
    void setUp() {
        BillingProperties properties = new BillingProperties(3, 3, 15, "http://panel", "/return", "simulated",
                new BillingProperties.Payphone("http://x", "", ""));
        service = new PlanCatalogService(planRepository, properties);

        freePlan = plan(PlanTier.FREE, 0);
        freePlan.getLimits().put(PlanFeature.MAX_ACTIVE_EVENTS, 1);
        freePlan.getLimits().put(PlanFeature.MAX_TEAMS_PER_EVENT, 8);
        proPlan = plan(PlanTier.PRO, 1500);
        lenient().when(planRepository.findByTier(PlanTier.FREE)).thenReturn(Optional.of(freePlan));
        lenient().when(planRepository.findByTier(PlanTier.PRO)).thenReturn(Optional.of(proPlan));
        lenient().when(planRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static BillingPlanEntity plan(PlanTier tier, int priceCents) {
        BillingPlanEntity plan = new BillingPlanEntity();
        plan.setTier(tier);
        plan.setPriceCents(priceCents);
        plan.setCurrency("USD");
        plan.setPeriodDays(30);
        plan.setLimits(new EnumMap<>(PlanFeature.class));
        return plan;
    }

    private static UpdatePlanRequest request(String name, Integer price, String currency, Integer period,
                                             PlanLimitRequest... limits) {
        return new UpdatePlanRequest(name, null, price, currency, period, List.of(limits));
    }

    @Test
    void getCatalog_thenListsTheFreePlanBeforeTheProPlanWithPriceOnlyOnTheLatter() {
        when(planRepository.findAll()).thenReturn(List.of(proPlan, freePlan));

        var catalog = service.getCatalog();

        assertThat(catalog.trialMonths()).isEqualTo(3);
        assertThat(catalog.graceDays()).isEqualTo(3);
        assertThat(catalog.plans()).extracting(PlanOfferResponse::plan).containsExactly(PlanTier.FREE, PlanTier.PRO);
        assertThat(catalog.plans().get(0).price()).isNull();
        assertThat(catalog.plans().get(1).price().amountCents()).isEqualTo(1500);
    }

    @Test
    void limitsOf_whenAPlanHasNoValueForAFeature_thenThatFeatureIsUnlimited() {
        assertThat(service.limitsOf(PlanTier.FREE)).isEqualTo(new PlanLimits(1, 8));
        assertThat(service.limitsOf(PlanTier.PRO)).isEqualTo(PlanLimits.UNLIMITED);
    }

    @Test
    void update_whenThePaidPlanIsEdited_thenTheTermsTextAndLimitsAreReplaced() {
        PlanOfferResponse updated = service.update(PlanTier.PRO, request("  Pro Plus  ", 2000, "eur", 60,
                new PlanLimitRequest("max_active_events", 10)));

        assertThat(updated.name()).isEqualTo("Pro Plus");
        assertThat(updated.price().amountCents()).isEqualTo(2000);
        assertThat(updated.price().currency()).isEqualTo("EUR");
        assertThat(updated.price().periodDays()).isEqualTo(60);
        assertThat(updated.limits()).hasSize(1);
        assertThat(proPlan.getLimits()).containsOnlyKeys(PlanFeature.MAX_ACTIVE_EVENTS);
    }

    @Test
    void update_whenTheFreePlanIsEdited_thenItKeepsCostingNothing() {
        service.update(PlanTier.FREE, request("", 999, "USD", 5, new PlanLimitRequest("MAX_TEAMS_PER_EVENT", 4)));

        assertThat(freePlan.getPriceCents()).isZero();
        assertThat(freePlan.getPeriodDays()).isEqualTo(30);
        assertThat(freePlan.getName()).isNull();
        assertThat(freePlan.getLimits()).containsOnlyKeys(PlanFeature.MAX_TEAMS_PER_EVENT);
    }

    @Test
    void update_whenTheLimitsListIsEmpty_thenThePlanBecomesUnlimited() {
        service.update(PlanTier.FREE, request(null, null, null, null));

        assertThat(service.limitsOf(PlanTier.FREE)).isEqualTo(PlanLimits.UNLIMITED);
    }

    @Test
    void update_whenThePaidPlanPriceIsNotPositive_thenRefuseItAndChangeNothing() {
        assertRefused(request(null, 0, "USD", 30), "priceCents", BillingError.PRICE_OUT_OF_RANGE);
        assertThat(proPlan.getPriceCents()).isEqualTo(1500);
    }

    @Test
    void update_whenThePeriodOrCurrencyIsInvalid_thenRefuseThem() {
        assertRefused(request(null, 1500, "USD", 0), "periodDays", BillingError.PERIOD_OUT_OF_RANGE);
        assertRefused(request(null, 1500, "US", 30), "currency", BillingError.INVALID_CURRENCY);
    }

    @Test
    void update_whenALimitIsUnknownOutOfRangeOrRepeated_thenRefuseIt() {
        assertRefused(request(null, 1500, "USD", 30, new PlanLimitRequest("COLOR", 1)), "limits",
                BillingError.UNKNOWN_FEATURE);
        assertRefused(request(null, 1500, "USD", 30, new PlanLimitRequest("MAX_ACTIVE_EVENTS", 0)), "limits",
                BillingError.LIMIT_OUT_OF_RANGE);
        assertRefused(request(null, 1500, "USD", 30, new PlanLimitRequest("MAX_ACTIVE_EVENTS", 1),
                new PlanLimitRequest("MAX_ACTIVE_EVENTS", 2)), "limits", BillingError.FEATURE_DUPLICATED);
    }

    private void assertRefused(UpdatePlanRequest request, String field, BillingError error) {
        assertThatThrownBy(() -> service.update(PlanTier.PRO, request))
                .isInstanceOfSatisfying(FieldValidationException.class,
                        refused -> assertThat(refused.getFieldErrors()).containsEntry(field, error.name()));
    }
}
