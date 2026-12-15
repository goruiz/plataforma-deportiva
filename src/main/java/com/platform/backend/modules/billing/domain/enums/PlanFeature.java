package com.platform.backend.modules.billing.domain.enums;

/**
 * The limits a plan can have, the list the platform owner chooses from when editing a plan. A plan has a limit when it
 * has a value for it and none (unlimited) otherwise. A new limit is a new value here plus the place that enforces it.
 */
public enum PlanFeature {
    /** Events upcoming or ongoing at once. */
    MAX_ACTIVE_EVENTS,
    /** Teams enrolled in one event. */
    MAX_TEAMS_PER_EVENT
}
