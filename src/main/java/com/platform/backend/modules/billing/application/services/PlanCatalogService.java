package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.domain.entities.BillingPlanEntity;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.irepositories.IPlanRepository;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import com.platform.backend.modules.billing.infrastructure.configuration.BillingProperties;
import com.platform.backend.modules.billing.presentation.requests.PlanLimitRequest.PlanLimitRequest;
import com.platform.backend.modules.billing.presentation.requests.UpdatePlanRequest.UpdatePlanRequest;
import com.platform.backend.modules.billing.presentation.responses.PlanLimitEntryResponse.PlanLimitEntryResponse;
import com.platform.backend.modules.billing.presentation.responses.PlanOfferResponse.PlanOfferResponse;
import com.platform.backend.modules.billing.presentation.responses.PlansCatalogResponse.PlansCatalogResponse;
import com.platform.backend.modules.billing.presentation.responses.PriceResponse.PriceResponse;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class PlanCatalogService implements IPlanCatalogService {

    private static final String PRICE_FIELD = "priceCents";
    private static final String CURRENCY_FIELD = "currency";
    private static final String PERIOD_FIELD = "periodDays";
    private static final String LIMITS_FIELD = "limits";

    /** What the system accepts, so a typo cannot publish a price of a million dollars or a limit of billions. */
    private static final int MAX_PRICE_CENTS = 1_000_000;
    private static final int MAX_PERIOD_DAYS = 366;
    private static final int MAX_LIMIT_VALUE = 100_000;
    private static final Pattern CURRENCY_FORMAT = Pattern.compile("[A-Z]{3}");

    private final IPlanRepository planRepository;
    private final BillingProperties properties;

    @Transactional(readOnly = true)
    @Override
    public PlansCatalogResponse getCatalog() {
        List<PlanOfferResponse> plans = planRepository.findAll().stream()
                .sorted(Comparator.comparing(BillingPlanEntity::getTier))
                .map(this::toOffer)
                .toList();
        return new PlansCatalogResponse(properties.trialMonths(), properties.graceDays(), plans);
    }

    @Transactional(readOnly = true)
    @Override
    public PlanLimits limitsOf(PlanTier tier) {
        return PlanLimits.from(requirePlan(tier).getLimits());
    }

    @Transactional(readOnly = true)
    @Override
    public BillingPlanEntity paidPlan() {
        return requirePlan(PlanTier.PRO);
    }

    @Transactional
    @Override
    public PlanOfferResponse update(PlanTier tier, UpdatePlanRequest request) {
        BillingPlanEntity plan = requirePlan(tier);
        Map<PlanFeature, Integer> limits = validatedLimits(request.limits());
        if (tier == PlanTier.PRO) {
            applyPaidTerms(plan, request);
        }
        plan.setName(blankToNull(request.name()));
        plan.setDescription(blankToNull(request.description()));
        plan.getLimits().clear();
        plan.getLimits().putAll(limits);
        return toOffer(planRepository.save(plan));
    }

    /** Only the paid plan has a price; the free plan keeps costing nothing whatever the request says. */
    private void applyPaidTerms(BillingPlanEntity plan, UpdatePlanRequest request) {
        if (request.priceCents() == null || request.priceCents() < 1 || request.priceCents() > MAX_PRICE_CENTS) {
            throw new FieldValidationException(PRICE_FIELD, BillingError.PRICE_OUT_OF_RANGE.name());
        }
        if (request.periodDays() == null || request.periodDays() < 1 || request.periodDays() > MAX_PERIOD_DAYS) {
            throw new FieldValidationException(PERIOD_FIELD, BillingError.PERIOD_OUT_OF_RANGE.name());
        }
        String currency = request.currency() == null ? "" : request.currency().trim().toUpperCase();
        if (!CURRENCY_FORMAT.matcher(currency).matches()) {
            throw new FieldValidationException(CURRENCY_FIELD, BillingError.INVALID_CURRENCY.name());
        }
        plan.setPriceCents(request.priceCents());
        plan.setPeriodDays(request.periodDays());
        plan.setCurrency(currency);
    }

    private Map<PlanFeature, Integer> validatedLimits(List<PlanLimitRequest> requested) {
        Map<PlanFeature, Integer> limits = new EnumMap<>(PlanFeature.class);
        for (PlanLimitRequest limit : requested) {
            PlanFeature feature = parseFeature(limit.feature());
            if (limit.value() < 1 || limit.value() > MAX_LIMIT_VALUE) {
                throw new FieldValidationException(LIMITS_FIELD, BillingError.LIMIT_OUT_OF_RANGE.name());
            }
            if (limits.put(feature, limit.value()) != null) {
                throw new FieldValidationException(LIMITS_FIELD, BillingError.FEATURE_DUPLICATED.name());
            }
        }
        return limits;
    }

    private PlanFeature parseFeature(String raw) {
        try {
            return PlanFeature.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException unknown) {
            throw new FieldValidationException(LIMITS_FIELD, BillingError.UNKNOWN_FEATURE.name());
        }
    }

    private PlanOfferResponse toOffer(BillingPlanEntity plan) {
        List<PlanLimitEntryResponse> limits = plan.getLimits().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new PlanLimitEntryResponse(entry.getKey(), entry.getValue()))
                .toList();
        PriceResponse price = plan.getTier() == PlanTier.PRO
                ? new PriceResponse(plan.getPriceCents(), plan.getCurrency(), plan.getPeriodDays())
                : null;
        return new PlanOfferResponse(plan.getTier(), plan.getName(), plan.getDescription(), limits, price);
    }

    private BillingPlanEntity requirePlan(PlanTier tier) {
        return planRepository.findByTier(tier)
                .orElseThrow(() -> new EntityNotFoundException("Plan not found: " + tier));
    }

    private String blankToNull(String text) {
        return StringUtils.hasText(text) ? text.trim() : null;
    }
}
