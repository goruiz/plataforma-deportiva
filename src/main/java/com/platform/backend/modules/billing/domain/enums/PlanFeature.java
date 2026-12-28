package com.platform.backend.modules.billing.domain.enums;

import com.platform.backend.modules.billing.domain.exception.BillingError;

import static com.platform.backend.modules.billing.domain.exception.BillingError.*;

/**
 * The numeric limits a plan can have, the list the platform owner chooses from when editing a plan. A plan has a limit
 * when it has a value for it and none (unlimited) otherwise. Each one knows the refusal it raises when it is used up.
 * A new limit is a new value here plus the place that enforces it.
 */
public enum PlanFeature {
    /** Active teams of the organization, in all its events together. */
    MAX_TEAMS(PLAN_TOTAL_TEAMS_REACHED),
    /** Events upcoming or ongoing at once. */
    MAX_ACTIVE_EVENTS(PLAN_EVENT_LIMIT_REACHED),
    /** Teams enrolled in one event. */
    MAX_TEAMS_PER_EVENT(PLAN_TEAM_LIMIT_REACHED),
    /** Sport complexes the organization registers. */
    MAX_SPORT_COMPLEXES(PLAN_COMPLEX_LIMIT_REACHED),
    /** Administrator accounts of the organization. */
    MAX_ADMINISTRATORS(PLAN_ADMIN_LIMIT_REACHED);

    private final BillingError refusal;

    PlanFeature(BillingError refusal) {
        this.refusal = refusal;
    }

    /** What clients receive when an organization tries to go past the limit. */
    public BillingError refusal() {
        return refusal;
    }
}
