package com.platform.backend.modules.billing.infrastructure.configuration;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PlanLockedRouteTest {

    private final UUID id = UUID.randomUUID();

    @Test
    void theEventItselfIsFoundAndItsDetailsAreFoundWithTheirOwnRoute() {
        assertThat(PlanLockedRoute.find("/events/" + id)).map(PlanLockedRoute.Match::route).contains(PlanLockedRoute.EVENT);
        assertThat(PlanLockedRoute.find("/events/" + id + "/standings")).map(PlanLockedRoute.Match::route)
                .contains(PlanLockedRoute.EVENT_DETAILS);
        assertThat(PlanLockedRoute.find("/events/" + id + "/championship/next")).map(PlanLockedRoute.Match::id).contains(id);
    }

    @Test
    void aWordWhereTheIdGoesIsNotAnItem() {
        assertThat(PlanLockedRoute.find("/events/search")).isEmpty();
        assertThat(PlanLockedRoute.find("/events/by-event-type/" + id)).isEmpty();
        assertThat(PlanLockedRoute.find("/matches/mine")).isEmpty();
        assertThat(PlanLockedRoute.find("/matches/by-court/" + id)).isEmpty();
    }

    @Test
    void theMatchesOfAnEventAreEventRoutesAndTheMatchItselfIsAMatchRoute() {
        assertThat(PlanLockedRoute.find("/matches/by-event/" + id)).map(PlanLockedRoute.Match::route)
                .contains(PlanLockedRoute.EVENT_MATCHES);
        assertThat(PlanLockedRoute.find("/matches/" + id + "/postpone")).map(PlanLockedRoute.Match::route)
                .contains(PlanLockedRoute.MATCH);
        assertThat(PlanLockedRoute.find("/match-events/by-match/" + id)).map(PlanLockedRoute.Match::route)
                .contains(PlanLockedRoute.MATCH_EVENTS);
        assertThat(PlanLockedRoute.find("/teams-events/by-event/" + id)).map(PlanLockedRoute.Match::route)
                .contains(PlanLockedRoute.EVENT_TEAMS);
    }

    @Test
    void anAdministratorCanStillDeleteTheEventAndTheComplexToFreeItsPlace() {
        assertThat(PlanLockedRoute.EVENT.allowsAdministratorMethod("DELETE")).isTrue();
        assertThat(PlanLockedRoute.EVENT.allowsAdministratorMethod("PUT")).isFalse();
        assertThat(PlanLockedRoute.SPORT_COMPLEX.allowsAdministratorMethod("DELETE")).isTrue();
        assertThat(PlanLockedRoute.EVENT_DETAILS.allowsAdministratorMethod("DELETE")).isFalse();
    }

    @Test
    void aPlayerOnlyLosesWhatIsInsideTheEvent() {
        assertThat(PlanLockedRoute.EVENT.blocksPlayersWhenLocked()).isFalse();
        assertThat(PlanLockedRoute.SPORT_COMPLEX.blocksPlayersWhenLocked()).isFalse();
        assertThat(PlanLockedRoute.EVENT_DETAILS.blocksPlayersWhenLocked()).isTrue();
        assertThat(PlanLockedRoute.MATCH.blocksPlayersWhenLocked()).isTrue();
    }

    @Test
    void somethingElseIsNoItem() {
        Optional<PlanLockedRoute.Match> found = PlanLockedRoute.find("/teams/" + id);
        assertThat(found).isEmpty();
    }
}
