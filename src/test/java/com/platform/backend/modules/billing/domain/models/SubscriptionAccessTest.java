package com.platform.backend.modules.billing.domain.models;

import com.platform.backend.modules.billing.domain.enums.AccessOverride;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.enums.SubscriptionState;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class SubscriptionAccessTest {

    private static final int GRACE_DAYS = 3;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 12, 0);
    private static final LocalDateTime TRIAL_ENDS = NOW.plusDays(10);

    private static SubscriptionAccess evaluate(LocalDateTime trialEndsAt, LocalDateTime paidUntil, AccessOverride override,
                                               LocalDateTime now) {
        return SubscriptionAccess.evaluate(trialEndsAt, paidUntil, override, PlanTier.PRO, now, GRACE_DAYS);
    }

    @Test
    void evaluate_whileCovered_thenThePlanIsTheOneTheOrganizationBought() {
        SubscriptionAccess access = SubscriptionAccess.evaluate(NOW.minusDays(40), NOW.plusDays(5), AccessOverride.NONE,
                PlanTier.BASIC, NOW, GRACE_DAYS);

        assertThat(access.plan()).isEqualTo(PlanTier.BASIC);
        assertThat(access.state()).isEqualTo(SubscriptionState.ACTIVE);
        assertThat(access.isPaid()).isTrue();
    }

    @Test
    void evaluate_afterTheCoveredDateAndTheGrace_thenFreeWhateverThePlanWas() {
        SubscriptionAccess access = SubscriptionAccess.evaluate(NOW.minusDays(40), NOW.minusDays(10), AccessOverride.NONE,
                PlanTier.LEAGUE, NOW, GRACE_DAYS);

        assertThat(access.plan()).isEqualTo(PlanTier.FREE);
        assertThat(access.isPaid()).isFalse();
    }

    @Test
    void evaluate_duringTheTrial_thenProInTrial() {
        SubscriptionAccess access = evaluate(TRIAL_ENDS, null, AccessOverride.NONE, NOW);

        assertThat(access.plan()).isEqualTo(PlanTier.PRO);
        assertThat(access.state()).isEqualTo(SubscriptionState.TRIAL);
        assertThat(access.coveredUntil()).isEqualTo(TRIAL_ENDS);
    }

    @Test
    void evaluate_whenTheTrialEndedAndNothingWasPaid_thenGraceFirstAndFreeAfterIt() {
        LocalDateTime justAfterTrial = TRIAL_ENDS.plusHours(1);
        LocalDateTime afterGrace = TRIAL_ENDS.plusDays(GRACE_DAYS).plusSeconds(1);

        assertThat(evaluate(TRIAL_ENDS, null, AccessOverride.NONE, justAfterTrial).state())
                .isEqualTo(SubscriptionState.GRACE);
        assertThat(evaluate(TRIAL_ENDS, null, AccessOverride.NONE, justAfterTrial).isPaid()).isTrue();
        assertThat(evaluate(TRIAL_ENDS, null, AccessOverride.NONE, afterGrace).plan()).isEqualTo(PlanTier.FREE);
        assertThat(evaluate(TRIAL_ENDS, null, AccessOverride.NONE, afterGrace).state()).isEqualTo(SubscriptionState.FREE);
    }

    @Test
    void evaluate_atTheExactInstantTheGraceEnds_thenItIsAlreadyFree() {
        LocalDateTime graceEnd = TRIAL_ENDS.plusDays(GRACE_DAYS);

        assertThat(evaluate(TRIAL_ENDS, null, AccessOverride.NONE, graceEnd.minusSeconds(1)).isPaid()).isTrue();
        assertThat(evaluate(TRIAL_ENDS, null, AccessOverride.NONE, graceEnd).isPaid()).isFalse();
    }

    @Test
    void evaluate_whenAPaymentCoversTheDate_thenProActive() {
        LocalDateTime paidUntil = TRIAL_ENDS.plusDays(30);

        SubscriptionAccess access = evaluate(TRIAL_ENDS, paidUntil, AccessOverride.NONE, TRIAL_ENDS.plusDays(5));

        assertThat(access.state()).isEqualTo(SubscriptionState.ACTIVE);
        assertThat(access.coveredUntil()).isEqualTo(paidUntil);
    }

    @Test
    void evaluate_whenThePaymentExpired_thenGraceAndThenFree() {
        LocalDateTime paidUntil = NOW.minusDays(1);
        LocalDateTime trialEndedLongAgo = NOW.minusMonths(4);

        assertThat(evaluate(trialEndedLongAgo, paidUntil, AccessOverride.NONE, NOW).state())
                .isEqualTo(SubscriptionState.GRACE);
        assertThat(evaluate(trialEndedLongAgo, paidUntil, AccessOverride.NONE, NOW.plusDays(5)).plan())
                .isEqualTo(PlanTier.FREE);
    }

    @Test
    void evaluate_whenForcedPro_thenProWhateverTheDatesSay() {
        SubscriptionAccess access = evaluate(NOW.minusYears(1), null, AccessOverride.FORCE_PRO, NOW);

        assertThat(access.plan()).isEqualTo(PlanTier.PRO);
        assertThat(access.state()).isEqualTo(SubscriptionState.FORCED_PRO);
    }

    @Test
    void evaluate_whenForcedFree_thenFreeEvenInsideTheTrial() {
        SubscriptionAccess access = evaluate(TRIAL_ENDS, TRIAL_ENDS.plusDays(30), AccessOverride.FORCE_FREE, NOW);

        assertThat(access.plan()).isEqualTo(PlanTier.FREE);
        assertThat(access.state()).isEqualTo(SubscriptionState.FORCED_FREE);
    }

    @Test
    void renewalStart_whenStillCovered_thenTheNewPeriodStartsWhereTheCurrentEnds() {
        LocalDateTime paidUntil = NOW.plusDays(5);

        assertThat(SubscriptionAccess.renewalStart(NOW.minusMonths(2), paidUntil, NOW)).isEqualTo(paidUntil);
    }

    @Test
    void renewalStart_whenTheTrialIsStillRunning_thenPayingDoesNotLoseItsDays() {
        assertThat(SubscriptionAccess.renewalStart(TRIAL_ENDS, null, NOW)).isEqualTo(TRIAL_ENDS);
    }

    @Test
    void renewalStart_whenEverythingExpired_thenTheNewPeriodStartsNow() {
        assertThat(SubscriptionAccess.renewalStart(NOW.minusMonths(5), NOW.minusDays(2), NOW)).isEqualTo(NOW);
    }
}
