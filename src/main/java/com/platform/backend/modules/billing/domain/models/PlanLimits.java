package com.platform.backend.modules.billing.domain.models;

import com.platform.backend.modules.billing.domain.enums.PlanFeature;

import java.util.Map;

/** What a plan allows; a null limit is "no limit". */
public record PlanLimits(Integer maxActiveEvents, Integer maxTeamsPerEvent) {

    public static final PlanLimits UNLIMITED = new PlanLimits(null, null);

    /** The limits a plan has configured; a feature it has no value for is unlimited. */
    public static PlanLimits from(Map<PlanFeature, Integer> limits) {
        return new PlanLimits(limits.get(PlanFeature.MAX_ACTIVE_EVENTS), limits.get(PlanFeature.MAX_TEAMS_PER_EVENT));
    }

    public boolean allowsActiveEvents(long alreadyActive) {
        return maxActiveEvents == null || alreadyActive < maxActiveEvents;
    }

    public boolean allowsTeamsInEvent(long alreadyEnrolled) {
        return maxTeamsPerEvent == null || alreadyEnrolled < maxTeamsPerEvent;
    }
}
