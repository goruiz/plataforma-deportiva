package com.platform.backend.modules.billing.domain.models;

import com.platform.backend.modules.billing.domain.enums.AccessOverride;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.enums.SubscriptionState;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * The plan an organization has at a given instant. It is worked out from the dates every time it is asked, never
 * stored, so it cannot go stale: the day after the covered date the plan is already Free, with no job in between.
 * <p>
 * The plan the organization bought ({@code coveredPlan}) lasts until the later of the trial end and the paid-until date
 * ({@code coveredUntil}), plus {@code graceDays} of tolerance, and then it is Free. What the platform owner forces by hand
 * wins over all of it.
 */
public record SubscriptionAccess(PlanTier plan, SubscriptionState state, LocalDateTime coveredUntil,
                                 LocalDateTime graceEndsAt) {

    public static SubscriptionAccess evaluate(LocalDateTime trialEndsAt, LocalDateTime paidUntil,
                                              AccessOverride override, PlanTier coveredPlan,
                                              LocalDateTime now, int graceDays) {
        LocalDateTime coveredUntil = latest(trialEndsAt, paidUntil);
        LocalDateTime graceEndsAt = coveredUntil.plusDays(graceDays);
        if (override == AccessOverride.FORCE_PRO) {
            return new SubscriptionAccess(coveredPlan, SubscriptionState.FORCED_PRO, coveredUntil, graceEndsAt);
        }
        if (override == AccessOverride.FORCE_FREE) {
            return new SubscriptionAccess(PlanTier.FREE, SubscriptionState.FORCED_FREE, coveredUntil, graceEndsAt);
        }
        if (now.isBefore(coveredUntil)) {
            boolean paidCovers = paidUntil != null && !paidUntil.isBefore(trialEndsAt);
            SubscriptionState state = paidCovers ? SubscriptionState.ACTIVE : SubscriptionState.TRIAL;
            return new SubscriptionAccess(coveredPlan, state, coveredUntil, graceEndsAt);
        }
        if (now.isBefore(graceEndsAt)) {
            return new SubscriptionAccess(coveredPlan, SubscriptionState.GRACE, coveredUntil, graceEndsAt);
        }
        return new SubscriptionAccess(PlanTier.FREE, SubscriptionState.FREE, coveredUntil, graceEndsAt);
    }

    /** Whether the organization has a plan it pays for (anything but Free). */
    public boolean isPaid() {
        return plan.isPaid();
    }

    /**
     * Where the next paid period starts: the covered date when it is still in the future (paying early never loses
     * days) and right now when it already passed.
     */
    public static LocalDateTime renewalStart(LocalDateTime trialEndsAt, LocalDateTime paidUntil, LocalDateTime now) {
        LocalDateTime coveredUntil = latest(trialEndsAt, paidUntil);
        return coveredUntil.isAfter(now) ? coveredUntil : now;
    }

    private static LocalDateTime latest(LocalDateTime trialEndsAt, LocalDateTime paidUntil) {
        Objects.requireNonNull(trialEndsAt, "trialEndsAt");
        return paidUntil != null && paidUntil.isAfter(trialEndsAt) ? paidUntil : trialEndsAt;
    }
}
