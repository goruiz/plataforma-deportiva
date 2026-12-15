package com.platform.backend.modules.billing.domain.models;

/** What a plan allows; a null limit is "no limit". */
public record PlanLimits(Integer maxActiveEvents, Integer maxTeamsPerEvent) {

    public static final PlanLimits UNLIMITED = new PlanLimits(null, null);

    public boolean allowsActiveEvents(long alreadyActive) {
        return maxActiveEvents == null || alreadyActive < maxActiveEvents;
    }

    public boolean allowsTeamsInEvent(long alreadyEnrolled) {
        return maxTeamsPerEvent == null || alreadyEnrolled < maxTeamsPerEvent;
    }
}
