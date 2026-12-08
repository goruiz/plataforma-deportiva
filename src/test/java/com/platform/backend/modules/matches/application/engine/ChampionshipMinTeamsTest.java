package com.platform.backend.modules.matches.application.engine;

import com.platform.backend.modules.events.domain.enums.EventFormatStructure;
import com.platform.backend.modules.matches.domain.enums.ChampionshipAction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.platform.backend.modules.matches.application.engine.ChampionshipSimulator.STRONGER_WINS;
import static com.platform.backend.modules.matches.application.engine.ChampionshipSimulator.rules;
import static org.assertj.core.api.Assertions.assertThat;

/** The minimum of teams an event asks for on top of what its format needs to start. */
class ChampionshipMinTeamsTest {

    private static ChampionshipRules leagueRules() {
        return rules(EventFormatStructure.ROUND_ROBIN, false, 0, 0, 0, 0, false, false, false);
    }

    @Test
    void requiredTeams_whenTheEventAsksForMoreThanTheFormat_thenTheEventsMinimumWins() {
        assertThat(ChampionshipProgress.requiredTeams(leagueRules().withMinTeams(6))).isEqualTo(6);
    }

    @Test
    void requiredTeams_whenTheEventAsksForLessThanTheFormat_thenTheFormatsOwnMinimumHolds() {
        ChampionshipRules swiss = rules(EventFormatStructure.SWISS, false, 5, 0, 0, 0, false, false, false);

        assertThat(ChampionshipProgress.requiredTeams(swiss.withMinTeams(2))).isEqualTo(6);
    }

    @Test
    void requiredTeams_whenTheEventSetsNoMinimum_thenItIsWhatTheFormatNeeds() {
        assertThat(ChampionshipProgress.requiredTeams(leagueRules().withMinTeams(null))).isEqualTo(2);
        assertThat(ChampionshipProgress.requiredTeams(leagueRules())).isEqualTo(2);
    }

    @Test
    void nextStep_whenFewerTeamsAreEnrolledThanTheEventsMinimum_thenTheChampionshipCannotStart() {
        ChampionshipSimulator championship = new ChampionshipSimulator(leagueRules().withMinTeams(6), 4, STRONGER_WINS);

        ChampionshipProgress.NextStep step = championship.nextStep();

        assertThat(step.action()).isEqualTo(ChampionshipAction.NOT_ENOUGH_TEAMS);
        assertThat(step.requiredTeams()).isEqualTo(6);
    }

    @Test
    void nextStep_whenTheEventsMinimumIsMet_thenTheCalendarCanBeGenerated() {
        ChampionshipSimulator championship = new ChampionshipSimulator(leagueRules().withMinTeams(6), 6, STRONGER_WINS);

        assertThat(championship.nextStep().action()).isEqualTo(ChampionshipAction.GENERATE_CALENDAR);
    }

    @Test
    void withMinTeams_doesNotChangeTheRestOfTheRules() {
        ChampionshipRules base = leagueRules();

        ChampionshipRules withMinimum = base.withMinTeams(8);

        assertThat(withMinimum.structure()).isEqualTo(base.structure());
        assertThat(withMinimum.pointsForWin()).isEqualTo(base.pointsForWin());
        assertThat(withMinimum.tiebreakers()).isEqualTo(base.tiebreakers());
        assertThat(withMinimum.minTeams()).isEqualTo(8);
        assertThat(base.minTeams()).isZero();
        assertThat(List.of(withMinimum)).hasSize(1);
    }
}
