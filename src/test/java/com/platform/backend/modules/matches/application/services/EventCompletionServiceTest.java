package com.platform.backend.modules.matches.application.services;

import com.platform.backend.modules.events.domain.entities.EventFormatsEntity;
import com.platform.backend.modules.events.domain.entities.EventsEntity;
import com.platform.backend.modules.events.domain.enums.EventFormatStructure;
import com.platform.backend.modules.events.domain.enums.EventStatus;
import com.platform.backend.modules.events.domain.irepositories.IEventRepository;
import com.platform.backend.modules.matches.domain.entities.MatchesEntity;
import com.platform.backend.modules.matches.domain.irepositories.IMatchRepository;
import com.platform.backend.modules.teams.domain.entities.TeamsEntity;
import com.platform.backend.modules.teams.domain.entities.TeamsEventsEntity;
import com.platform.backend.modules.teams.domain.irepositories.ITeamsEventsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** An event whose championship is over is marked finished by itself; any other event is left as it is. */
@ExtendWith(MockitoExtension.class)
class EventCompletionServiceTest {

    @Mock private IEventRepository eventRepository;
    @Mock private ITeamsEventsRepository teamsEventsRepository;
    @Mock private IMatchRepository matchRepository;

    @InjectMocks
    private EventCompletionService eventCompletionService;

    private EventsEntity event;
    private TeamsEntity homeTeam;
    private TeamsEntity awayTeam;

    @BeforeEach
    void setUp() {
        event = new EventsEntity();
        event.setId(UUID.randomUUID());
        event.setStatus(EventStatus.ACTIVE.name());
        event.setEventFormat(leagueFormat());
        homeTeam = team("Tigres");
        awayTeam = team("Leones");
        lenient().when(eventRepository.findActiveById(event.getId())).thenReturn(Optional.of(event));
    }

    private static EventFormatsEntity leagueFormat() {
        EventFormatsEntity format = new EventFormatsEntity();
        format.setName("Liga");
        format.setStructure(EventFormatStructure.ROUND_ROBIN);
        return format;
    }

    private static TeamsEntity team(String name) {
        TeamsEntity team = new TeamsEntity();
        team.setId(UUID.randomUUID());
        team.setName(name);
        return team;
    }

    private void givenBothTeamsAreEnrolled() {
        TeamsEventsEntity home = new TeamsEventsEntity();
        home.setTeam(homeTeam);
        TeamsEventsEntity away = new TeamsEventsEntity();
        away.setTeam(awayTeam);
        when(teamsEventsRepository.findAllActiveByEventId(event.getId())).thenReturn(List.of(home, away));
    }

    private void givenTheOnlyMatchIs(Integer homeGoals, Integer awayGoals) {
        MatchesEntity match = new MatchesEntity();
        match.setId(UUID.randomUUID());
        match.setEventId(event.getId());
        match.setHomeTeamId(homeTeam.getId());
        match.setAwayTeamId(awayTeam.getId());
        match.setMatchDate(LocalDateTime.now().minusDays(1));
        match.setHomeScore(homeGoals);
        match.setAwayScore(awayGoals);
        when(matchRepository.findAllActiveByEventId(event.getId())).thenReturn(List.of(match));
    }

    @Test
    void finishEventIfChampionshipIsOver_whenEveryMatchHasItsResult_thenTheEventIsFinished() {
        givenBothTeamsAreEnrolled();
        givenTheOnlyMatchIs(2, 1);

        eventCompletionService.finishEventIfChampionshipIsOver(event.getId());

        assertThat(event.getStatus()).isEqualTo(EventStatus.FINISHED.name());
        verify(eventRepository).save(event);
    }

    @Test
    void finishEventIfChampionshipIsOver_whenAMatchStillHasNoResult_thenTheEventStaysAsItIs() {
        givenBothTeamsAreEnrolled();
        givenTheOnlyMatchIs(null, null);

        eventCompletionService.finishEventIfChampionshipIsOver(event.getId());

        assertThat(event.getStatus()).isEqualTo(EventStatus.ACTIVE.name());
        verify(eventRepository, never()).save(any());
    }

    @Test
    void finishEventIfChampionshipIsOver_whenTheChampionshipHasNoMatchesYet_thenTheEventStaysAsItIs() {
        givenBothTeamsAreEnrolled();
        when(matchRepository.findAllActiveByEventId(event.getId())).thenReturn(List.of());

        eventCompletionService.finishEventIfChampionshipIsOver(event.getId());

        assertThat(event.getStatus()).isEqualTo(EventStatus.ACTIVE.name());
        verify(eventRepository, never()).save(any());
    }

    @Test
    void finishEventIfChampionshipIsOver_whenTheEventHasNoFormat_thenItHasNoChampionshipToFinish() {
        event.setEventFormat(null);

        eventCompletionService.finishEventIfChampionshipIsOver(event.getId());

        verifyNoInteractions(teamsEventsRepository, matchRepository);
        verify(eventRepository, never()).save(any());
    }

    @Test
    void finishEventIfChampionshipIsOver_whenTheFormatHasNoRules_thenItHasNoChampionshipToFinish() {
        EventFormatsEntity withoutRules = new EventFormatsEntity();
        withoutRules.setName("Sin reglas");
        event.setEventFormat(withoutRules);

        eventCompletionService.finishEventIfChampionshipIsOver(event.getId());

        verifyNoInteractions(teamsEventsRepository, matchRepository);
        verify(eventRepository, never()).save(any());
    }

    @Test
    void finishEventIfChampionshipIsOver_whenTheEventIsCancelled_thenItIsNotTouched() {
        event.setStatus(EventStatus.CANCELLED.name());

        eventCompletionService.finishEventIfChampionshipIsOver(event.getId());

        assertThat(event.getStatus()).isEqualTo(EventStatus.CANCELLED.name());
        verifyNoInteractions(teamsEventsRepository, matchRepository);
        verify(eventRepository, never()).save(any());
    }

    @Test
    void finishEventIfChampionshipIsOver_whenTheEventIsAlreadyFinished_thenNothingIsDoneAgain() {
        event.setStatus(EventStatus.FINISHED.name());

        eventCompletionService.finishEventIfChampionshipIsOver(event.getId());

        verifyNoInteractions(teamsEventsRepository, matchRepository);
        verify(eventRepository, never()).save(any());
    }

    @Test
    void finishEventIfChampionshipIsOver_whenTheEventDoesNotExist_thenNothingHappens() {
        UUID unknownEventId = UUID.randomUUID();
        when(eventRepository.findActiveById(unknownEventId)).thenReturn(Optional.empty());

        eventCompletionService.finishEventIfChampionshipIsOver(unknownEventId);

        verify(eventRepository, never()).save(any());
    }
}
