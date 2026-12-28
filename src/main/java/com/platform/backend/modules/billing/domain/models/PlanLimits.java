package com.platform.backend.modules.billing.domain.models;

import com.platform.backend.modules.billing.domain.enums.PlanCapability;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * What a plan allows: a number for each limit it has (a feature without one is unlimited) and the capabilities it
 * includes.
 */
public record PlanLimits(Map<PlanFeature, Integer> limits, Set<PlanCapability> capabilities) {

    /** Whoever has no plan to apply (the platform owner's own records) can do everything. */
    public static final PlanLimits UNLIMITED = new PlanLimits(Map.of(), EnumSet.allOf(PlanCapability.class));

    public PlanLimits {
        EnumMap<PlanFeature, Integer> limitsCopy = new EnumMap<>(PlanFeature.class);
        limitsCopy.putAll(limits);
        EnumSet<PlanCapability> capabilitiesCopy = EnumSet.noneOf(PlanCapability.class);
        capabilitiesCopy.addAll(capabilities);
        limits = Collections.unmodifiableMap(limitsCopy);
        capabilities = Collections.unmodifiableSet(capabilitiesCopy);
    }

    /** The limits and capabilities a plan has configured; a feature it has no value for is unlimited. */
    public static PlanLimits from(Map<PlanFeature, Integer> limits, Collection<PlanCapability> capabilities) {
        return new PlanLimits(limits, Set.copyOf(capabilities));
    }

    /** These limits with the feature limited to {@code value}; a null value changes nothing. */
    public PlanLimits withLimit(PlanFeature feature, Integer value) {
        if (value == null) {
            return this;
        }
        EnumMap<PlanFeature, Integer> changed = new EnumMap<>(PlanFeature.class);
        changed.putAll(limits);
        changed.put(feature, value);
        return new PlanLimits(changed, capabilities);
    }

    /** The limit of the feature, or null when the plan has none. */
    public Integer limitOf(PlanFeature feature) {
        return limits.get(feature);
    }

    /** Whether one more of the feature fits, given how many are already used. */
    public boolean allows(PlanFeature feature, long alreadyUsed) {
        Integer limit = limits.get(feature);
        return limit == null || alreadyUsed < limit;
    }

    public boolean includes(PlanCapability capability) {
        return capabilities.contains(capability);
    }
}
