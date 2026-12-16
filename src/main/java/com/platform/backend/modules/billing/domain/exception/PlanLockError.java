package com.platform.backend.modules.billing.domain.exception;

/**
 * Why something an organization already has can no longer be used or changed because its plan no longer covers it
 * (the plan ended or went down). The constant's name is the stable code clients receive as the {@code message} of the
 * 403 (or of the 400, for {@link #PLAN_TEAMS_OVER_LIMIT}), so they can explain it in their own language.
 */
public enum PlanLockError {

    /** The administrator account is over the plan's limit: it can look at everything but cannot change anything. */
    PLAN_ADMIN_LOCKED,

    /** The event, or the complex, is over the plan's limit: it is kept as it is until the plan is back or it is deleted. */
    PLAN_ITEM_LOCKED,

    /** The event is over the plan's limit and a player cannot reach it for now (what they are told does not mention plans). */
    EVENT_UNAVAILABLE,

    /** The event has more teams than the plan allows, so its calendar cannot be generated. */
    PLAN_TEAMS_OVER_LIMIT
}
