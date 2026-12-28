package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.enums.BillingTerm;
import com.platform.backend.modules.billing.domain.enums.PlanCapability;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.irepositories.IPlanRepository;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import com.platform.backend.modules.billing.domain.models.TermPrice;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import com.platform.backend.modules.billing.presentation.requests.PlanLimitRequest.PlanLimitRequest;
import com.platform.backend.modules.billing.presentation.requests.TermDiscountRequest.TermDiscountRequest;
import com.platform.backend.modules.billing.presentation.requests.UpdatePlanRequest.UpdatePlanRequest;
import com.platform.backend.modules.billing.presentation.responses.PlanOfferResponse.PlanOfferResponse;
import com.platform.backend.modules.billing.presentation.responses.TermPriceResponse.TermPriceResponse;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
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
    private BillingPlanEntity basicPlan;

    @BeforeEach
    void setUp() {
        BillingProperties properties = new BillingProperties(3, null, 3, "");
        service = new PlanCatalogService(planRepository, properties);

        freePlan = plan(PlanTier.FREE, 0);
        freePlan.getLimits().put(PlanFeature.MAX_ACTIVE_EVENTS, 1);
        freePlan.getLimits().put(PlanFeature.MAX_TEAMS_PER_EVENT, 8);
        proPlan = plan(PlanTier.PRO, 1500);
        basicPlan = plan(PlanTier.BASIC, 800);
        basicPlan.getCapabilities().add(PlanCapability.ADVANCED_FORMATS);
        lenient().when(planRepository.findByTier(PlanTier.FREE)).thenReturn(Optional.of(freePlan));
        lenient().when(planRepository.findByTier(PlanTier.PRO)).thenReturn(Optional.of(proPlan));
        lenient().when(planRepository.findByTier(PlanTier.BASIC)).thenReturn(Optional.of(basicPlan));
        lenient().when(planRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static BillingPlanEntity plan(PlanTier tier, int priceCents) {
        BillingPlanEntity plan = new BillingPlanEntity();
        plan.setTier(tier);
        plan.setPriceCents(priceCents);
        plan.setCurrency("USD");
        plan.setPeriodDays(30);
        plan.setLimits(new EnumMap<>(PlanFeature.class));
        plan.setCapabilities(EnumSet.noneOf(PlanCapability.class));
        return plan;
    }

    private static UpdatePlanRequest request(String name, Integer price, String currency, Integer period,
                                             PlanLimitRequest... limits) {
        return new UpdatePlanRequest(name, null, price, currency, period, List.of(limits), List.of());
    }

    private static UpdatePlanRequest requestWithCapabilities(String... capabilities) {
        return new UpdatePlanRequest(null, null, 800, "USD", 30, List.of(), List.of(capabilities));
    }

    @Test
    void getCatalog_thenListsThePlansFromSmallestToLargestWithPriceOnlyOnThePaidOnes() {
        when(planRepository.findAll()).thenReturn(List.of(proPlan, basicPlan, freePlan));

        var catalog = service.getCatalog();

        assertThat(catalog.trialMonths()).isEqualTo(3);
        assertThat(catalog.graceDays()).isEqualTo(3);
        assertThat(catalog.plans()).extracting(PlanOfferResponse::plan).containsExactly(PlanTier.FREE, PlanTier.BASIC, PlanTier.PRO);
        assertThat(catalog.plans().get(0).price()).isNull();
        assertThat(catalog.plans().get(1).price().amountCents()).isEqualTo(800);
        assertThat(catalog.plans().get(1).capabilities()).containsExactly(PlanCapability.ADVANCED_FORMATS);
        assertThat(catalog.plans().get(2).price().amountCents()).isEqualTo(1500);
    }

    @Test
    void limitsOf_whenAPlanHasNoValueForAFeature_thenThatFeatureIsUnlimited() {
        PlanLimits free = service.limitsOf(PlanTier.FREE);
        assertThat(free.limits()).isEqualTo(Map.of(PlanFeature.MAX_ACTIVE_EVENTS, 1, PlanFeature.MAX_TEAMS_PER_EVENT, 8));
        assertThat(free.capabilities()).isEmpty();
        assertThat(service.limitsOf(PlanTier.PRO).limits()).isEmpty();
        assertThat(service.limitsOf(PlanTier.BASIC).includes(PlanCapability.ADVANCED_FORMATS)).isTrue();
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

        assertThat(service.limitsOf(PlanTier.FREE).limits()).isEmpty();
    }

    @Test
    void update_whenCapabilitiesAreTicked_thenThePlanHasExactlyThose() {
        PlanOfferResponse updated = service.update(PlanTier.BASIC,
                requestWithCapabilities("export_reports", "EXPORT_REPORTS"));

        assertThat(updated.capabilities()).containsExactly(PlanCapability.EXPORT_REPORTS);
        assertThat(basicPlan.getCapabilities()).containsExactly(PlanCapability.EXPORT_REPORTS);
    }

    @Test
    void update_whenNoCapabilityIsTicked_thenThePlanIncludesNone() {
        service.update(PlanTier.BASIC, requestWithCapabilities());

        assertThat(basicPlan.getCapabilities()).isEmpty();
    }

    @Test
    void update_whenACapabilityIsUnknown_thenRefuseItAndChangeNothing() {
        assertThatThrownBy(() -> service.update(PlanTier.BASIC, requestWithCapabilities("TELEPORT")))
                .isInstanceOfSatisfying(FieldValidationException.class,
                        refused -> assertThat(refused.getFieldErrors())
                                .containsEntry("capabilities", BillingError.UNKNOWN_CAPABILITY.name()));
        assertThat(basicPlan.getCapabilities()).containsExactly(PlanCapability.ADVANCED_FORMATS);
    }

    @Test
    void update_whenAnyPaidPlanIsEdited_thenItsPriceCanChange() {
        PlanOfferResponse updated = service.update(PlanTier.BASIC, request(null, 900, "USD", 30));

        assertThat(updated.price().amountCents()).isEqualTo(900);
    }

    @Test
    void paidPlan_whenAskedForTheFreePlan_thenRefuseIt() {
        assertThatThrownBy(() -> service.paidPlan(PlanTier.FREE)).isInstanceOf(FieldValidationException.class);
        assertThat(service.paidPlan(PlanTier.BASIC)).isSameAs(basicPlan);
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

    private static UpdatePlanRequest requestWithDiscounts(TermDiscountRequest... discounts) {
        return new UpdatePlanRequest(null, null, 1499, "USD", 30, List.of(), List.of(), List.of(discounts));
    }

    @Test
    void update_whenDiscountsAreSent_thenEachTermIsPricedFromTheMonthlyPriceEndingInNinetyNine() {
        proPlan.getTermPrices().put(BillingTerm.ANNUAL, new TermPrice(20, 14299));

        PlanOfferResponse updated = service.update(PlanTier.PRO, requestWithDiscounts(
                new TermDiscountRequest("quarterly", 10), new TermDiscountRequest("SEMIANNUAL", 15)));

        assertThat(updated.price().termPrices()).extracting(TermPriceResponse::term, TermPriceResponse::months,
                TermPriceResponse::amountCents, TermPriceResponse::discountPercent).containsExactly(
                org.assertj.core.groups.Tuple.tuple(BillingTerm.QUARTERLY, 3, 3999, 10),
                org.assertj.core.groups.Tuple.tuple(BillingTerm.SEMIANNUAL, 6, 7599, 15),
                org.assertj.core.groups.Tuple.tuple(BillingTerm.ANNUAL, 12, 14299, 20));
    }

    @Test
    void update_whenOnlyTheMonthlyPriceChanges_thenTheTermsKeepTheirDiscountAndArePricedAgain() {
        proPlan.getTermPrices().put(BillingTerm.ANNUAL, new TermPrice(20, 14299));

        service.update(PlanTier.PRO, request(null, 1999, "USD", 30));

        assertThat(proPlan.getTermPrices()).containsEntry(BillingTerm.ANNUAL, new TermPrice(20, 19099));
    }

    @Test
    void update_whenNoDiscountIsWritten_thenEveryTermGetsItsDefaultOne() {
        proPlan.getTermPrices().put(BillingTerm.ANNUAL, new TermPrice(40, 10799));

        service.update(PlanTier.PRO, requestWithDiscounts());

        assertThat(proPlan.getTermPrices()).containsOnly(Map.entry(BillingTerm.QUARTERLY, new TermPrice(10, 3999)),
                Map.entry(BillingTerm.SEMIANNUAL, new TermPrice(15, 7599)),
                Map.entry(BillingTerm.ANNUAL, new TermPrice(20, 14299)));
    }

    @Test
    void getCatalog_whenAPlanHasNothingSavedForATerm_thenItShowsItsDefaultDiscount() {
        when(planRepository.findAll()).thenReturn(List.of(proPlan));

        var termPrices = service.getCatalog().plans().get(0).price().termPrices();

        assertThat(termPrices).extracting(TermPriceResponse::discountPercent).containsExactly(10, 15, 20);
    }

    @Test
    void update_whenADiscountIsUnknownOutOfRangeOrRepeated_thenRefuseItAndChangeNothing() {
        proPlan.getTermPrices().put(BillingTerm.ANNUAL, new TermPrice(20, 14299));

        assertRefused(requestWithDiscounts(new TermDiscountRequest("DECADE", 10)), "termDiscounts", BillingError.UNKNOWN_TERM);
        assertRefused(requestWithDiscounts(new TermDiscountRequest("ANNUAL", 0)), "termDiscounts",
                BillingError.DISCOUNT_OUT_OF_RANGE);
        assertRefused(requestWithDiscounts(new TermDiscountRequest("ANNUAL", 91)), "termDiscounts",
                BillingError.DISCOUNT_OUT_OF_RANGE);
        assertRefused(requestWithDiscounts(new TermDiscountRequest("ANNUAL", 10), new TermDiscountRequest("annual", 20)),
                "termDiscounts", BillingError.TERM_DUPLICATED);
        assertThat(proPlan.getTermPrices()).containsOnly(Map.entry(BillingTerm.ANNUAL, new TermPrice(20, 14299)));
    }

    @Test
    void update_whenTheFreePlanIsEdited_thenDiscountsAreIgnored() {
        service.update(PlanTier.FREE, requestWithDiscounts(new TermDiscountRequest("ANNUAL", 10)));

        assertThat(freePlan.getTermPrices()).isEmpty();
    }

    private void assertRefused(UpdatePlanRequest request, String field, BillingError error) {
        assertThatThrownBy(() -> service.update(PlanTier.PRO, request))
                .isInstanceOfSatisfying(FieldValidationException.class,
                        refused -> assertThat(refused.getFieldErrors()).containsEntry(field, error.name()));
    }
}
