package com.platform.backend.modules.matches.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanOverageService;
import com.platform.backend.modules.courts.domain.entities.CourtsEntity;
import com.platform.backend.modules.courts.domain.irepositories.ICourtRepository;
import com.platform.backend.modules.events.domain.entities.EventsEntity;
import com.platform.backend.modules.events.domain.irepositories.IEventRepository;
import com.platform.backend.modules.matches.application.iservices.IEventCompletionService;
import com.platform.backend.modules.matches.application.iservices.IMatchTimingService;
import com.platform.backend.modules.matches.application.mappers.MatchMapper;
import com.platform.backend.modules.matches.domain.entities.MatchesEntity;
import com.platform.backend.modules.matches.domain.enums.MatchStage;
import com.platform.backend.modules.matches.domain.exception.MatchError;
import com.platform.backend.modules.matches.domain.irepositories.IMatchDisputeRepository;
import com.platform.backend.modules.matches.domain.irepositories.IMatchRepository;
import com.platform.backend.modules.matches.presentation.requests.CreateMatchRequest.CreateMatchRequest;
import com.platform.backend.modules.matches.presentation.requests.UpdateMatchRequest.UpdateMatchRequest;
import com.platform.backend.modules.matches.presentation.responses.MatchResponse.MatchResponse;
import com.platform.backend.modules.players.domain.entities.PlayersEntity;
import com.platform.backend.modules.players.domain.irepositories.IPlayerRepository;
import com.platform.backend.modules.players.domain.entities.TeamMembersEntity;
import com.platform.backend.modules.players.domain.irepositories.ITeamMemberRepository;
import com.platform.backend.modules.teams.domain.entities.TeamsEntity;
import com.platform.backend.modules.teams.domain.irepositories.ITeamRepository;
import com.platform.backend.modules.teams.domain.irepositories.ITeamsEventsRepository;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import com.platform.backend.shared.infraestructure.tenancy.TenantTestSupport;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchesServiceTest {

    // 75 minutes: a 60-minute match with a 15-minute break, the slot the calendar generator reserves.
    private static final int SLOT_MINUTES = 75;

    @Mock private IPlanOverageService planOverageService;
    @Mock private IMatchRepository matchRepository;
    @Mock private IMatchTimingService matchTimingService;
    @Mock private IEventRepository eventRepository;
    @Mock private ITeamRepository teamRepository;
    @Mock private ITeamsEventsRepository teamsEventsRepository;
    @Mock private ICourtRepository courtRepository;
    @Mock private IPlayerRepository playerRepository;
    @Mock private ITeamMemberRepository teamMemberRepository;
    @Mock private IMatchDisputeRepository disputeRepository;
    @Mock private MatchResultPolicy resultPolicy;
    @Mock private IEventCompletionService eventCompletionService;
    @Spy private MatchMapper matchMapper = Mappers.getMapper(MatchMapper.class);

    @InjectMocks
    private MatchesService matchesService;

    @BeforeEach
    void setUp() {
        // The timing service is a collaborator with its own tests: here it just applies the slot to each match.
        lenient().when(matchTimingService.getEndTimes(any())).thenAnswer(invocation -> {
            Collection<MatchesEntity> matches = invocation.getArgument(0);
            Map<UUID, LocalDateTime> endTimes = new HashMap<>();
            matches.forEach(match -> endTimes.put(match.getId(), match.getMatchDate().plusMinutes(SLOT_MINUTES)));
            return endTimes;
        });
        lenient().when(matchTimingService.hasEnded(any(), any())).thenAnswer(invocation -> {
            MatchesEntity match = invocation.getArgument(0);
            LocalDateTime now = invocation.getArgument(1);
            return !match.getMatchDate().plusMinutes(SLOT_MINUTES).isAfter(now);
        });
        lenient().when(matchRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        // By default every team is enrolled in its event: the tests about enrollment say otherwise.
        lenient().when(teamsEventsRepository.existsActiveByTeamIdAndEventId(any(), any())).thenReturn(true);
    }

    private static MatchesEntity match(LocalDateTime kickOff, String status) {
        MatchesEntity match = new MatchesEntity();
        match.setId(UUID.randomUUID());
        match.setEventId(UUID.randomUUID());
        match.setHomeTeamId(UUID.randomUUID());
        match.setAwayTeamId(UUID.randomUUID());
        match.setMatchDate(kickOff);
        match.setStatus(status);
        return match;
    }

    private static UpdateMatchRequest scores(Integer home, Integer away) {
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setHomeScore(home);
        request.setAwayScore(away);
        return request;
    }

    private MatchesEntity storedMatch(LocalDateTime kickOff, String status) {
        MatchesEntity match = match(kickOff, status);
        when(matchRepository.findActiveById(match.getId())).thenReturn(Optional.of(match));
        return match;
    }

    private static LocalDateTime hoursAgo(int hours) {
        return LocalDateTime.now().minusHours(hours);
    }

    @AfterEach
    void clearSecurityContext() {
        TenantTestSupport.actAsNobody();
    }

    // ─── the event, teams and court of a match must be the caller's own ─────────

    private static final UUID OWN_EVENT_ID = UUID.randomUUID();
    private static final UUID OWN_HOME_TEAM_ID = UUID.randomUUID();
    private static final UUID OWN_AWAY_TEAM_ID = UUID.randomUUID();
    private static final UUID OWN_COURT_ID = UUID.randomUUID();

    private void givenTheOrganizationOwnsTheEventTheTeamsAndTheCourt() {
        lenient().when(eventRepository.findActiveById(OWN_EVENT_ID)).thenReturn(Optional.of(new EventsEntity()));
        lenient().when(teamRepository.findActiveById(OWN_HOME_TEAM_ID)).thenReturn(Optional.of(new TeamsEntity()));
        lenient().when(teamRepository.findActiveById(OWN_AWAY_TEAM_ID)).thenReturn(Optional.of(new TeamsEntity()));
        lenient().when(courtRepository.findActiveById(OWN_COURT_ID)).thenReturn(Optional.of(new CourtsEntity()));
    }

    private static CreateMatchRequest newMatchOf(UUID eventId, UUID homeTeamId, UUID awayTeamId, UUID courtId) {
        CreateMatchRequest request = new CreateMatchRequest();
        request.setEventId(eventId);
        request.setHomeTeamId(homeTeamId);
        request.setAwayTeamId(awayTeamId);
        request.setCourtId(courtId);
        request.setMatchDate(LocalDateTime.now().plusDays(3));
        return request;
    }

    @Test
    void create_whenAnOrganizationAdministratorUsesTheirOwnEventTeamsAndCourt_thenTheMatchIsSaved() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        givenTheOrganizationOwnsTheEventTheTeamsAndTheCourt();

        matchesService.create(newMatchOf(OWN_EVENT_ID, OWN_HOME_TEAM_ID, OWN_AWAY_TEAM_ID, OWN_COURT_ID));

        verify(matchRepository).save(any(MatchesEntity.class));
    }

    @Test
    void create_whenAnOrganizationAdministratorUsesAnEventOfAnotherOrganization_thenRejectTheEventWithoutSaving() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        givenTheOrganizationOwnsTheEventTheTeamsAndTheCourt();
        UUID foreignEventId = UUID.randomUUID();
        when(eventRepository.findActiveById(foreignEventId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> matchesService.create(
                newMatchOf(foreignEventId, OWN_HOME_TEAM_ID, OWN_AWAY_TEAM_ID, null)))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("eventId", "EVENT_NOT_FOUND")));

        verify(matchRepository, never()).save(any());
    }

    @Test
    void create_whenAnOrganizationAdministratorSendsNoEvent_thenRejectTheEvent() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());

        assertThatThrownBy(() -> matchesService.create(newMatchOf(null, OWN_HOME_TEAM_ID, OWN_AWAY_TEAM_ID, null)))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("eventId", "EVENT_NOT_FOUND")));
    }

    @Test
    void create_whenAnOrganizationAdministratorUsesATeamOfAnotherOrganization_thenRejectThatTeam() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        givenTheOrganizationOwnsTheEventTheTeamsAndTheCourt();
        UUID foreignTeamId = UUID.randomUUID();
        when(teamRepository.findActiveById(foreignTeamId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> matchesService.create(newMatchOf(OWN_EVENT_ID, OWN_HOME_TEAM_ID, foreignTeamId, null)))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("awayTeamId", "TEAM_NOT_FOUND")));
    }

    @Test
    void create_whenAnOrganizationAdministratorUsesACourtOfAnotherOrganization_thenRejectThatCourt() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        givenTheOrganizationOwnsTheEventTheTeamsAndTheCourt();
        UUID foreignCourtId = UUID.randomUUID();
        when(courtRepository.findActiveById(foreignCourtId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> matchesService.create(
                newMatchOf(OWN_EVENT_ID, OWN_HOME_TEAM_ID, OWN_AWAY_TEAM_ID, foreignCourtId)))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("courtId", "COURT_NOT_FOUND")));
    }

    @Test
    void create_whenTheCallerSeesEverything_thenTheReferencesAreNotLookedUp() {
        TenantTestSupport.actAsPlatformOwner();

        matchesService.create(newMatchOf(null, OWN_HOME_TEAM_ID, OWN_AWAY_TEAM_ID, null));

        // The names in the answer are read in one query each; what is not looked up is the existence of the references.
        verify(eventRepository, never()).findActiveById(any());
        verify(teamRepository, never()).findActiveById(any());
        verifyNoInteractions(courtRepository);
        verify(matchRepository).save(any(MatchesEntity.class));
    }

    @Test
    void update_whenAnOrganizationAdministratorMovesTheMatchToAnotherOrganizationsEvent_thenRejectTheEvent() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        MatchesEntity stored = storedMatch(LocalDateTime.now().plusDays(2), "SCHEDULED");
        UUID foreignEventId = UUID.randomUUID();
        when(eventRepository.findActiveById(foreignEventId)).thenReturn(Optional.empty());
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setEventId(foreignEventId);

        assertThatThrownBy(() -> matchesService.update(stored.getId(), request))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("eventId", "EVENT_NOT_FOUND")));

        verify(matchRepository, never()).save(any());
    }

    @Test
    void update_whenAnOrganizationAdministratorOnlyChangesTheScore_thenNoReferenceIsLookedUp() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        MatchesEntity stored = storedMatch(hoursAgo(5), "SCHEDULED");

        matchesService.update(stored.getId(), scores(2, 1));

        verify(eventRepository, never()).findActiveById(any());
        verify(teamRepository, never()).findActiveById(any());
        verifyNoInteractions(courtRepository);
        assertThat(stored.getHomeScore()).isEqualTo(2);
    }

    // ─── the names that label a match ───────────────────────────────────────────

    private static TeamsEntity teamNamed(UUID id, String name) {
        TeamsEntity team = new TeamsEntity();
        team.setId(id);
        team.setName(name);
        return team;
    }

    @Test
    void getByEventId_whenTheTeamsAndTheEventAreVisible_thenEachMatchCarriesTheirNames() {
        MatchesEntity match = match(LocalDateTime.now().plusDays(1), "SCHEDULED");
        EventsEntity event = new EventsEntity();
        event.setId(match.getEventId());
        event.setName("Copa Quito");
        when(matchRepository.findAllActiveByEventId(match.getEventId())).thenReturn(List.of(match));
        when(teamRepository.findAllActiveByIds(any()))
                .thenReturn(List.of(teamNamed(match.getHomeTeamId(), "Tigres"), teamNamed(match.getAwayTeamId(), "Leones")));
        when(eventRepository.findAllActiveByIds(any())).thenReturn(List.of(event));

        MatchResponse response = matchesService.getByEventId(match.getEventId()).get(0);

        assertThat(response.getHomeTeamName()).isEqualTo("Tigres");
        assertThat(response.getAwayTeamName()).isEqualTo("Leones");
        assertThat(response.getEventName()).isEqualTo("Copa Quito");
    }

    @Test
    void getByEventId_whenTheCallerDoesNotSeeATeamOrTheEventHasNoName_thenThoseNamesAreSimplyMissing() {
        MatchesEntity match = match(LocalDateTime.now().plusDays(1), "SCHEDULED");
        EventsEntity unnamedEvent = new EventsEntity();
        unnamedEvent.setId(match.getEventId());
        when(matchRepository.findAllActiveByEventId(match.getEventId())).thenReturn(List.of(match));
        when(teamRepository.findAllActiveByIds(any())).thenReturn(List.of(teamNamed(match.getHomeTeamId(), "Tigres")));
        when(eventRepository.findAllActiveByIds(any())).thenReturn(List.of(unnamedEvent));

        MatchResponse response = matchesService.getByEventId(match.getEventId()).get(0);

        assertThat(response.getHomeTeamName()).isEqualTo("Tigres");
        assertThat(response.getAwayTeamName()).isNull();
        assertThat(response.getEventName()).isNull();
    }

    @Test
    void getByEventId_whenThereAreNoMatches_thenNoNameIsLookedUp() {
        UUID eventId = UUID.randomUUID();
        when(matchRepository.findAllActiveByEventId(eventId)).thenReturn(List.of());

        assertThat(matchesService.getByEventId(eventId)).isEmpty();

        verify(teamRepository, never()).findAllActiveByIds(any());
    }

    // ─── recording a result ─────────────────────────────────────────────────────

    @Test
    void update_whenAResultIsRecordedBeforeTheMatchEnds_thenRefusedWithTheCodeOnTheScoreField() {
        MatchesEntity inProgressSlot = storedMatch(LocalDateTime.now().minusMinutes(30), "SCHEDULED"); // ends in 45 minutes

        assertThatThrownBy(() -> matchesService.update(inProgressSlot.getId(), scores(2, 1)))
                .isInstanceOfSatisfying(FieldValidationException.class, ex ->
                        assertThat(ex.getFieldErrors()).containsEntry("homeScore", MatchError.RESULT_BEFORE_MATCH_END.name()));
        verify(matchRepository, never()).save(any());
    }

    @Test
    void update_whenOnlyTheAwayScoreIsSentBeforeTheEnd_thenTheErrorIsOnTheAwayScoreField() {
        MatchesEntity future = storedMatch(LocalDateTime.now().plusHours(2), "SCHEDULED");

        assertThatThrownBy(() -> matchesService.update(future.getId(), scores(null, 3)))
                .isInstanceOfSatisfying(FieldValidationException.class, ex ->
                        assertThat(ex.getFieldErrors()).containsKey("awayScore"));
    }

    @Test
    void update_whenAResultIsRecordedOnceTheMatchEnded_thenItIsSavedAndTheMatchIsFinished() {
        MatchesEntity played = storedMatch(hoursAgo(3), "SCHEDULED");

        MatchResponse response = matchesService.update(played.getId(), scores(2, 1));

        assertThat(response.getStatus()).isEqualTo("FINISHED");
        assertThat(response.getHomeScore()).isEqualTo(2);
        assertThat(response.getAwayScore()).isEqualTo(1);
        verify(matchRepository).save(played);
    }

    @Test
    void update_whenAResultIsRecordedExactlyWhenTheMatchEnds_thenItIsAccepted() {
        // kick-off 75 minutes ago: the slot is over this very minute (the rule is "from 11:15", not "after")
        MatchesEntity justEnded = storedMatch(LocalDateTime.now().minusMinutes(SLOT_MINUTES).minusSeconds(1), "SCHEDULED");

        assertThat(matchesService.update(justEnded.getId(), scores(0, 0)).getStatus()).isEqualTo("FINISHED");
    }

    @Test
    void update_whenTheRequestSetsAStatusItself_thenItIsRespectedEvenIfAResultComesWithIt() {
        MatchesEntity played = storedMatch(hoursAgo(3), "SCHEDULED");
        UpdateMatchRequest request = scores(3, 0);
        request.setStatus("COMPLETED");

        assertThat(matchesService.update(played.getId(), request).getStatus()).isEqualTo("COMPLETED");
    }

    @Test
    void update_whenAPostponedMatchGetsAResult_thenItStaysPostponedBecauseItWasNotPlayedAsScheduled() {
        MatchesEntity postponed = storedMatch(hoursAgo(3), "POSTPONED");

        assertThat(matchesService.update(postponed.getId(), scores(1, 1)).getStatus()).isEqualTo("POSTPONED");
    }

    @Test
    void update_whenNoResultIsSent_thenAFutureMatchCanStillBeEdited() {
        MatchesEntity future = storedMatch(LocalDateTime.now().plusDays(2), "SCHEDULED");
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setLocation("Estadio Norte");

        MatchResponse response = matchesService.update(future.getId(), request);

        assertThat(response.getLocation()).isEqualTo("Estadio Norte");
        assertThat(response.getStatus()).isEqualTo("SCHEDULED");
    }

    @Test
    void update_whenTheRequestMovesTheMatchIntoTheFutureAndSendsAResult_thenRefused() {
        MatchesEntity played = storedMatch(hoursAgo(3), "FINISHED");
        UpdateMatchRequest request = scores(2, 1);
        request.setMatchDate(LocalDateTime.now().plusDays(5));

        assertThatThrownBy(() -> matchesService.update(played.getId(), request)).isInstanceOf(FieldValidationException.class);
    }

    // ─── once the match has started its data is fixed ────────────────────────────

    private static void assertRefusedAsAlreadyStarted(Runnable update, String field) {
        assertThatThrownBy(update::run)
                .isInstanceOfSatisfying(FieldValidationException.class, ex ->
                        assertThat(ex.getFieldErrors()).containsEntry(field, MatchError.MATCH_ALREADY_STARTED.name()));
    }

    @Test
    void update_whenAStartedMatchChangesATeam_thenRefusedOnThatField() {
        MatchesEntity started = storedMatch(LocalDateTime.now().minusMinutes(10), "SCHEDULED");
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setHomeTeamId(UUID.randomUUID());

        assertRefusedAsAlreadyStarted(() -> matchesService.update(started.getId(), request), "homeTeamId");
        verify(matchRepository, never()).save(any());
    }

    @Test
    void update_whenAStartedMatchChangesItsDate_itsPlaceOrItsCourt_thenRefusedOnThatField() {
        MatchesEntity started = storedMatch(LocalDateTime.now().minusMinutes(10), "IN_PROGRESS");

        UpdateMatchRequest newDate = new UpdateMatchRequest();
        newDate.setMatchDate(LocalDateTime.now().plusDays(3));
        assertRefusedAsAlreadyStarted(() -> matchesService.update(started.getId(), newDate), "matchDate");

        UpdateMatchRequest newPlace = new UpdateMatchRequest();
        newPlace.setLocation("Otro estadio");
        assertRefusedAsAlreadyStarted(() -> matchesService.update(started.getId(), newPlace), "location");

        UpdateMatchRequest newCourt = new UpdateMatchRequest();
        newCourt.setCourtId(UUID.randomUUID());
        assertRefusedAsAlreadyStarted(() -> matchesService.update(started.getId(), newCourt), "courtId");
    }

    @Test
    void update_whenAStartedMatchSendsItsDataUnchangedAlongWithAStatus_thenOnlyTheStatusChanges() {
        // the mobile app sends every field on each save: the ones that did not change must not be a problem
        MatchesEntity started = storedMatch(LocalDateTime.now().minusMinutes(10), "SCHEDULED");
        started.setLocation("Estadio Norte");
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setHomeTeamId(started.getHomeTeamId());
        request.setAwayTeamId(started.getAwayTeamId());
        request.setMatchDate(started.getMatchDate());
        request.setLocation("Estadio Norte");
        request.setEventId(started.getEventId());
        request.setStatus("IN_PROGRESS");

        MatchResponse response = matchesService.update(started.getId(), request);

        assertThat(response.getStatus()).isEqualTo("IN_PROGRESS");
        assertThat(response.getLocation()).isEqualTo("Estadio Norte");
    }

    @Test
    void update_whenAStartedMatchOnlyChangesItsStatus_thenAccepted() {
        MatchesEntity started = storedMatch(LocalDateTime.now().minusMinutes(10), "SCHEDULED");
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setStatus("SUSPENDED");

        assertThat(matchesService.update(started.getId(), request).getStatus()).isEqualTo("SUSPENDED");
    }

    @Test
    void update_whenAnEndedMatchOnlyGetsItsResult_thenAccepted() {
        MatchesEntity ended = storedMatch(hoursAgo(3), "SCHEDULED");

        MatchResponse response = matchesService.update(ended.getId(), scores(3, 2));

        assertThat(response.getHomeScore()).isEqualTo(3);
        assertThat(response.getStatus()).isEqualTo("FINISHED");
    }

    @Test
    void update_whenAMatchHasNotStartedYet_thenItsDataCanChange() {
        MatchesEntity upcoming = storedMatch(LocalDateTime.now().plusHours(2), "SCHEDULED");
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setHomeTeamId(UUID.randomUUID());
        request.setMatchDate(LocalDateTime.now().plusDays(1));
        request.setLocation("Estadio Sur");

        MatchResponse response = matchesService.update(upcoming.getId(), request);

        assertThat(response.getHomeTeamId()).isEqualTo(request.getHomeTeamId());
        assertThat(response.getLocation()).isEqualTo("Estadio Sur");
    }

    @Test
    void update_whenTheMatchStartsRightNow_thenItsDataIsAlreadyFixed() {
        // from the very kick-off, not after it
        MatchesEntity startingNow = storedMatch(LocalDateTime.now().minusSeconds(1), "SCHEDULED");
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setLocation("Otro estadio");

        assertRefusedAsAlreadyStarted(() -> matchesService.update(startingNow.getId(), request), "location");
    }

    @Test
    void update_whenAPostponedMatchPassedItsOldDate_thenItsDataCanStillBeCorrected() {
        // it was never played: until it is rescheduled its data is not fixed
        MatchesEntity postponed = storedMatch(hoursAgo(5), "POSTPONED");
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setHomeTeamId(UUID.randomUUID());

        assertThat(matchesService.update(postponed.getId(), request).getHomeTeamId()).isEqualTo(request.getHomeTeamId());
    }

    // ─── responses ──────────────────────────────────────────────────────────────

    @Test
    void getByEventId_whenCalled_thenEveryMatchCarriesWhenItEnds() {
        UUID eventId = UUID.randomUUID();
        LocalDateTime kickOff = LocalDateTime.of(2026, 10, 17, 10, 0);
        MatchesEntity stored = match(kickOff, "SCHEDULED");
        when(matchRepository.findAllActiveByEventId(eventId)).thenReturn(List.of(stored));

        List<MatchResponse> responses = matchesService.getByEventId(eventId);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getEndsAt()).isEqualTo(kickOff.plusMinutes(SLOT_MINUTES));
    }

    // ─── finishing ended matches by themselves ──────────────────────────────────

    @Test
    void finishEndedMatches_whenTheirTimeIsOver_thenOnlyThoseAreFinished() {
        MatchesEntity ended = match(hoursAgo(3), "SCHEDULED");
        MatchesEntity stillInItsSlot = match(LocalDateTime.now().minusMinutes(20), "IN_PROGRESS");
        MatchesEntity endedRescheduled = match(hoursAgo(2), "RESCHEDULED");
        when(matchRepository.findAllActiveByStatusInAndStartedBy(any(), any()))
                .thenReturn(List.of(ended, stillInItsSlot, endedRescheduled));

        int finished = matchesService.finishEndedMatches();

        assertThat(finished).isEqualTo(2);
        assertThat(ended.getStatus()).isEqualTo("FINISHED");
        assertThat(endedRescheduled.getStatus()).isEqualTo("FINISHED");
        assertThat(stillInItsSlot.getStatus()).isEqualTo("IN_PROGRESS");
        verify(matchRepository).save(ended);
        verify(matchRepository).save(endedRescheduled);
        verify(matchRepository, never()).save(stillInItsSlot);
    }

    @Test
    void finishEndedMatches_whenAskingForTheStartedMatches_thenOnlyTheAutoFinishableStatusesAreRequested() {
        when(matchRepository.findAllActiveByStatusInAndStartedBy(any(), any())).thenReturn(List.of());

        matchesService.finishEndedMatches();

        verify(matchRepository).findAllActiveByStatusInAndStartedBy(
                org.mockito.ArgumentMatchers.argThat(statuses -> statuses.containsAll(List.of("SCHEDULED", "RESCHEDULED", "IN_PROGRESS"))
                        && statuses.size() == 3),
                any());
    }

    @Test
    void finishEndedMatches_whenNothingEnded_thenNothingIsSaved() {
        when(matchRepository.findAllActiveByStatusInAndStartedBy(any(), any()))
                .thenReturn(List.of(match(LocalDateTime.now().minusMinutes(5), "SCHEDULED")));

        assertThat(matchesService.finishEndedMatches()).isZero();
        verify(matchRepository, never()).save(any());
    }

    @Test
    void finishEndedMatches_forOneEvent_thenOnlyItsOpenMatchesWhoseTimeIsOverAreFinished() {
        UUID eventId = UUID.randomUUID();
        MatchesEntity ended = match(hoursAgo(3), "SCHEDULED");
        MatchesEntity postponed = match(hoursAgo(3), "POSTPONED");
        MatchesEntity cancelled = match(hoursAgo(3), "CANCELLED");
        MatchesEntity alreadyFinished = match(hoursAgo(3), "FINISHED");
        MatchesEntity upcoming = match(LocalDateTime.now().plusDays(1), "SCHEDULED");
        when(matchRepository.findAllActiveByEventId(eventId)).thenReturn(List.of(ended, postponed, cancelled, alreadyFinished, upcoming));

        int finished = matchesService.finishEndedMatches(eventId);

        assertThat(finished).isEqualTo(1);
        assertThat(ended.getStatus()).isEqualTo("FINISHED");
        assertThat(postponed.getStatus()).isEqualTo("POSTPONED");
        assertThat(cancelled.getStatus()).isEqualTo("CANCELLED");
        assertThat(upcoming.getStatus()).isEqualTo("SCHEDULED");
    }

    // ─── a league's matches are managed by whoever created the league ─────────

    private static final UUID MOBILE_ACCOUNT_ID = UUID.randomUUID();

    private void givenTheEventWasCreatedBy(UUID eventId, UUID creatorId) {
        EventsEntity event = new EventsEntity();
        event.setCreatedBy(creatorId);
        when(eventRepository.findActiveById(eventId)).thenReturn(Optional.of(event));
    }

    private void givenAMobileAccountAndAnEventOfSomeoneElse(MatchesEntity match) {
        TenantTestSupport.actAsMobileAccount(MOBILE_ACCOUNT_ID, "juan@email.com");
        givenTheEventWasCreatedBy(match.getEventId(), UUID.randomUUID());
    }

    @Test
    void update_whenAMobileAccountDidNotCreateTheEvent_thenForbiddenAndNothingChanges() {
        MatchesEntity stored = storedMatch(LocalDateTime.now().plusDays(1), "SCHEDULED");
        givenAMobileAccountAndAnEventOfSomeoneElse(stored);

        assertThatThrownBy(() -> matchesService.update(stored.getId(), scores(1, 0)))
                .isInstanceOf(AccessDeniedException.class);
        verify(matchRepository, never()).save(any());
    }

    @Test
    void update_whenAMobileAccountCreatedTheEvent_thenItCanRecordTheResult() {
        MatchesEntity stored = storedMatch(hoursAgo(3), "SCHEDULED");
        TenantTestSupport.actAsMobileAccount(MOBILE_ACCOUNT_ID, "juan@email.com");
        givenTheEventWasCreatedBy(stored.getEventId(), MOBILE_ACCOUNT_ID);

        assertThat(matchesService.update(stored.getId(), scores(2, 1)).getHomeScore()).isEqualTo(2);
    }

    @Test
    void update_whenAMobileAccountMovesTheMatchToAnEventOfSomeoneElse_thenForbidden() {
        MatchesEntity stored = storedMatch(LocalDateTime.now().plusDays(1), "SCHEDULED");
        TenantTestSupport.actAsMobileAccount(MOBILE_ACCOUNT_ID, "juan@email.com");
        givenTheEventWasCreatedBy(stored.getEventId(), MOBILE_ACCOUNT_ID);
        UUID foreignEventId = UUID.randomUUID();
        givenTheEventWasCreatedBy(foreignEventId, UUID.randomUUID());
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setEventId(foreignEventId);

        assertThatThrownBy(() -> matchesService.update(stored.getId(), request)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void create_whenAMobileAccountDidNotCreateTheEvent_thenForbidden() {
        TenantTestSupport.actAsMobileAccount(MOBILE_ACCOUNT_ID, "juan@email.com");
        givenTheEventWasCreatedBy(OWN_EVENT_ID, UUID.randomUUID());

        assertThatThrownBy(() -> matchesService.create(newMatchOf(OWN_EVENT_ID, OWN_HOME_TEAM_ID, OWN_AWAY_TEAM_ID, null)))
                .isInstanceOf(AccessDeniedException.class);
        verify(matchRepository, never()).save(any());
    }

    @Test
    void create_whenAMobileAccountSendsNoEvent_thenForbidden() {
        TenantTestSupport.actAsMobileAccount(MOBILE_ACCOUNT_ID, "juan@email.com");

        assertThatThrownBy(() -> matchesService.create(newMatchOf(null, OWN_HOME_TEAM_ID, OWN_AWAY_TEAM_ID, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void postponeSuspendAndDelete_whenAMobileAccountDidNotCreateTheEvent_thenForbidden() {
        MatchesEntity stored = storedMatch(LocalDateTime.now().plusDays(1), "SCHEDULED");
        givenAMobileAccountAndAnEventOfSomeoneElse(stored);

        assertThatThrownBy(() -> matchesService.postpone(stored.getId())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> matchesService.suspend(stored.getId())).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> matchesService.delete(stored.getId())).isInstanceOf(AccessDeniedException.class);
        assertThat(stored.getStatus()).isEqualTo("SCHEDULED");
    }

    @Test
    void update_whenAnAdministratorDoesNotOwnTheEvent_thenItIsStillAllowed() {
        // The organization an administrator works for is enforced by the tenancy filter: here the match is visible.
        MatchesEntity stored = storedMatch(hoursAgo(3), "SCHEDULED");
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID(), UUID.randomUUID());

        assertThat(matchesService.update(stored.getId(), scores(1, 1)).getAwayScore()).isEqualTo(1);
    }

    // ─── "my matches": the matches of the teams the caller plays for ────────

    @Test
    void getMine_whenThePlayerHasATeam_thenItsMatchesAreReturned() {
        TenantTestSupport.actAsMobileAccount(MOBILE_ACCOUNT_ID, "juan@email.com");
        TeamsEntity team = new TeamsEntity();
        team.setId(UUID.randomUUID());
        PlayersEntity player = new PlayersEntity();
        player.setId(UUID.randomUUID());
        when(playerRepository.findByEmail("juan@email.com")).thenReturn(Optional.of(player));
        when(teamMemberRepository.findAllActiveByPlayerId(player.getId())).thenReturn(List.of(TeamMembersEntity.of(player, team)));
        MatchesEntity ofTheTeam = match(LocalDateTime.now().plusDays(2), "SCHEDULED");
        when(matchRepository.findAllActiveByTeamId(team.getId())).thenReturn(List.of(ofTheTeam));

        assertThat(matchesService.getMine()).extracting(MatchResponse::getId).containsExactly(ofTheTeam.getId());
    }

    @Test
    void getMine_whenThePlayerPlaysForTeamsOfSeveralOrganizations_thenTheMatchesOfAllOfThemAreReturnedByDate() {
        TenantTestSupport.actAsMobileAccount(MOBILE_ACCOUNT_ID, "juan@email.com");
        TeamsEntity first = new TeamsEntity();
        first.setId(UUID.randomUUID());
        TeamsEntity second = new TeamsEntity();
        second.setId(UUID.randomUUID());
        PlayersEntity player = new PlayersEntity();
        player.setId(UUID.randomUUID());
        when(playerRepository.findByEmail("juan@email.com")).thenReturn(Optional.of(player));
        when(teamMemberRepository.findAllActiveByPlayerId(player.getId()))
                .thenReturn(List.of(TeamMembersEntity.of(player, first), TeamMembersEntity.of(player, second)));
        MatchesEntity later = match(LocalDateTime.now().plusDays(9), "SCHEDULED");
        MatchesEntity sooner = match(LocalDateTime.now().plusDays(2), "SCHEDULED");
        when(matchRepository.findAllActiveByTeamId(first.getId())).thenReturn(List.of(later));
        when(matchRepository.findAllActiveByTeamId(second.getId())).thenReturn(List.of(sooner));

        assertThat(matchesService.getMine()).extracting(MatchResponse::getId).containsExactly(sooner.getId(), later.getId());
    }

    @Test
    void getMine_whenTheEventOfAMatchIsLockedByThePlan_thenThatMatchIsLeftOut() {
        TenantTestSupport.actAsMobileAccount(MOBILE_ACCOUNT_ID, "juan@email.com");
        TeamsEntity team = new TeamsEntity();
        team.setId(UUID.randomUUID());
        PlayersEntity player = new PlayersEntity();
        player.setId(UUID.randomUUID());
        when(playerRepository.findByEmail("juan@email.com")).thenReturn(Optional.of(player));
        when(teamMemberRepository.findAllActiveByPlayerId(player.getId())).thenReturn(List.of(TeamMembersEntity.of(player, team)));
        MatchesEntity available = match(LocalDateTime.now().plusDays(2), "SCHEDULED");
        MatchesEntity ofLockedEvent = match(LocalDateTime.now().plusDays(1), "SCHEDULED");
        when(matchRepository.findAllActiveByTeamId(team.getId())).thenReturn(List.of(available, ofLockedEvent));
        when(planOverageService.isEventLocked(available.getEventId())).thenReturn(false);
        when(planOverageService.isEventLocked(ofLockedEvent.getEventId())).thenReturn(true);

        assertThat(matchesService.getMine()).extracting(MatchResponse::getId).containsExactly(available.getId());
    }

    @Test
    void getMine_whenThereIsNoPlayerOrTheyHaveNoTeam_thenThereAreNoMatches() {
        TenantTestSupport.actAsMobileAccount(MOBILE_ACCOUNT_ID, "juan@email.com");
        when(playerRepository.findByEmail("juan@email.com")).thenReturn(Optional.empty());

        assertThat(matchesService.getMine()).isEmpty();

        PlayersEntity withoutTeam = new PlayersEntity();
        withoutTeam.setId(UUID.randomUUID());
        when(playerRepository.findByEmail("juan@email.com")).thenReturn(Optional.of(withoutTeam));
        when(teamMemberRepository.findAllActiveByPlayerId(withoutTeam.getId())).thenReturn(List.of());

        assertThat(matchesService.getMine()).isEmpty();
        verify(matchRepository, never()).findAllActiveByTeamId(any());
    }

    @Test
    void getMine_whenThePlayerWasDeleted_thenThereAreNoMatches() {
        TenantTestSupport.actAsMobileAccount(MOBILE_ACCOUNT_ID, "juan@email.com");
        PlayersEntity deleted = new PlayersEntity();
        deleted.setDeletedAt(LocalDateTime.now());
        when(playerRepository.findByEmail("juan@email.com")).thenReturn(Optional.of(deleted));

        assertThat(matchesService.getMine()).isEmpty();
    }

    // ─── the matches of a court ─────────────────────────────────────────────────

    @Test
    void getByCourtId_whenNoStartIsGiven_thenEveryMatchOfTheCourtIsReturnedWithItsEnd() {
        UUID courtId = UUID.randomUUID();
        MatchesEntity inTheCourt = match(LocalDateTime.of(2026, 11, 10, 10, 0), "SCHEDULED");
        when(courtRepository.findActiveById(courtId)).thenReturn(Optional.of(new CourtsEntity()));
        when(matchRepository.findAllActiveByCourtId(courtId)).thenReturn(List.of(inTheCourt));

        List<MatchResponse> matches = matchesService.getByCourtId(courtId, null);

        assertThat(matches).singleElement().satisfies(response -> {
            assertThat(response.getId()).isEqualTo(inTheCourt.getId());
            assertThat(response.getEndsAt()).isEqualTo(LocalDateTime.of(2026, 11, 10, 11, 15));
        });
        verify(matchRepository, never()).findAllActiveByCourtIdFrom(any(), any());
    }

    @Test
    void getByCourtId_whenAStartIsGiven_thenOnlyTheMatchesFromThenAreAskedFor() {
        UUID courtId = UUID.randomUUID();
        LocalDateTime from = LocalDateTime.of(2026, 11, 10, 0, 0);
        when(courtRepository.findActiveById(courtId)).thenReturn(Optional.of(new CourtsEntity()));
        when(matchRepository.findAllActiveByCourtIdFrom(courtId, from)).thenReturn(List.of());

        assertThat(matchesService.getByCourtId(courtId, from)).isEmpty();
        verify(matchRepository, never()).findAllActiveByCourtId(any());
    }

    @Test
    void getByCourtId_whenTheCourtIsNotVisibleToTheCaller_thenNotFoundAndNoMatchIsRead() {
        UUID courtId = UUID.randomUUID();
        when(courtRepository.findActiveById(courtId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> matchesService.getByCourtId(courtId, null)).isInstanceOf(EntityNotFoundException.class);
        verifyNoInteractions(matchRepository);
    }

    @Test
    void getByCourtIdOnDate_whenTheCourtIsVisible_thenTheMatchesOfThatDay() {
        UUID courtId = UUID.randomUUID();
        LocalDate day = LocalDate.of(2026, 11, 10);
        MatchesEntity thatDay = match(day.atTime(18, 0), "SCHEDULED");
        when(courtRepository.findActiveById(courtId)).thenReturn(Optional.of(new CourtsEntity()));
        when(matchRepository.findAllActiveByCourtIdAndDate(courtId, day)).thenReturn(List.of(thatDay));

        assertThat(matchesService.getByCourtIdOnDate(courtId, day)).extracting(MatchResponse::getId)
                .containsExactly(thatDay.getId());
    }

    @Test
    void getByCourtIdOnDate_whenTheCourtIsNotVisibleToTheCaller_thenNotFound() {
        UUID courtId = UUID.randomUUID();
        when(courtRepository.findActiveById(courtId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> matchesService.getByCourtIdOnDate(courtId, LocalDate.of(2026, 11, 10)))
                .isInstanceOf(EntityNotFoundException.class);
    }

    // ─── validating a result ─────────────────────────────────────────────────────

    @Test
    void validateResult_whenTheMatchHasAResult_thenItIsStampedWithWhenAndByWhom() {
        UUID validatorId = UUID.randomUUID();
        TenantTestSupport.actAsOrganizationAdmin(validatorId, UUID.randomUUID());
        MatchesEntity played = storedMatch(hoursAgo(5), "FINISHED");
        played.setHomeScore(2);
        played.setAwayScore(1);

        MatchResponse response = matchesService.validateResult(played.getId());

        assertThat(played.getResultValidatedBy()).isEqualTo(validatorId);
        assertThat(response.getResultValidatedAt()).isNotNull();
    }

    @Test
    void validateResult_whenTheMatchHasNoResult_thenItIsRefused() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID(), UUID.randomUUID());
        MatchesEntity notPlayed = storedMatch(hoursAgo(5), "SCHEDULED");

        assertThatThrownBy(() -> matchesService.validateResult(notPlayed.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(MatchError.RESULT_NOT_RECORDED.name());
        assertThat(notPlayed.getResultValidatedAt()).isNull();
    }

    @Test
    void validateResult_whenADisputeIsOpen_thenItIsRefused() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID(), UUID.randomUUID());
        MatchesEntity disputed = storedMatch(hoursAgo(5), "FINISHED");
        disputed.setHomeScore(0);
        disputed.setAwayScore(0);
        when(disputeRepository.existsOpenByMatchId(disputed.getId())).thenReturn(true);

        assertThatThrownBy(() -> matchesService.validateResult(disputed.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(MatchError.HAS_OPEN_DISPUTES.name());
    }

    @Test
    void validateResult_whenTheCallerIsNotAnAdministratorNorTheCreatorOfTheEvent_thenItIsRefused() {
        TenantTestSupport.actAsMobileAccount(UUID.randomUUID(), "juan@email.com");
        MatchesEntity played = storedMatch(hoursAgo(5), "FINISHED");
        played.setHomeScore(1);
        played.setAwayScore(0);
        when(eventRepository.findActiveById(played.getEventId())).thenReturn(Optional.of(new EventsEntity()));

        assertThatThrownBy(() -> matchesService.validateResult(played.getId())).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void getAll_whenAMatchHasOpenDisputes_thenItsResponseCountsThem() {
        MatchesEntity disputed = match(hoursAgo(5), "FINISHED");
        MatchesEntity calm = match(hoursAgo(4), "FINISHED");
        when(matchRepository.findAllActive()).thenReturn(List.of(disputed, calm));
        when(disputeRepository.countOpenByMatch()).thenReturn(Map.of(disputed.getId(), 2));

        assertThat(matchesService.getAll()).extracting(MatchResponse::getOpenDisputeCount).containsExactly(2, 0);
    }

    // ─── the two teams of a match: different, and both enrolled in its event ────

    @Test
    void create_whenTheHomeAndAwayTeamsAreTheSame_thenRejectedOnTheAwayTeamFieldWithoutSaving() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        givenTheOrganizationOwnsTheEventTheTeamsAndTheCourt();

        assertThatThrownBy(() -> matchesService.create(
                newMatchOf(OWN_EVENT_ID, OWN_HOME_TEAM_ID, OWN_HOME_TEAM_ID, null)))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("awayTeamId", MatchError.SAME_TEAM.name())));

        verify(matchRepository, never()).save(any());
    }

    @Test
    void create_whenTheHomeTeamIsNotEnrolledInTheEvent_thenRejectedOnTheHomeTeamField() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        givenTheOrganizationOwnsTheEventTheTeamsAndTheCourt();
        when(teamsEventsRepository.existsActiveByTeamIdAndEventId(OWN_HOME_TEAM_ID, OWN_EVENT_ID)).thenReturn(false);

        assertThatThrownBy(() -> matchesService.create(
                newMatchOf(OWN_EVENT_ID, OWN_HOME_TEAM_ID, OWN_AWAY_TEAM_ID, null)))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("homeTeamId", MatchError.TEAM_NOT_IN_EVENT.name())));

        verify(matchRepository, never()).save(any());
    }

    @Test
    void create_whenTheAwayTeamIsNotEnrolledInTheEvent_thenRejectedOnTheAwayTeamField() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        givenTheOrganizationOwnsTheEventTheTeamsAndTheCourt();
        when(teamsEventsRepository.existsActiveByTeamIdAndEventId(OWN_AWAY_TEAM_ID, OWN_EVENT_ID)).thenReturn(false);

        assertThatThrownBy(() -> matchesService.create(
                newMatchOf(OWN_EVENT_ID, OWN_HOME_TEAM_ID, OWN_AWAY_TEAM_ID, null)))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("awayTeamId", MatchError.TEAM_NOT_IN_EVENT.name())));
    }

    @Test
    void update_whenTheRequestSetsTheSameTeamOnBothSides_thenRejectedOnTheAwayTeamField() {
        MatchesEntity upcoming = storedMatch(LocalDateTime.now().plusHours(2), "SCHEDULED");
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setAwayTeamId(upcoming.getHomeTeamId());

        assertThatThrownBy(() -> matchesService.update(upcoming.getId(), request))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("awayTeamId", MatchError.SAME_TEAM.name())));

        verify(matchRepository, never()).save(any());
    }

    @Test
    void update_whenTheRequestChangesATeamToOneNotEnrolledInTheEvent_thenRejectedOnThatTeamField() {
        MatchesEntity upcoming = storedMatch(LocalDateTime.now().plusHours(2), "SCHEDULED");
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setHomeTeamId(UUID.randomUUID());
        when(teamsEventsRepository.existsActiveByTeamIdAndEventId(request.getHomeTeamId(), upcoming.getEventId()))
                .thenReturn(false);

        assertThatThrownBy(() -> matchesService.update(upcoming.getId(), request))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("homeTeamId", MatchError.TEAM_NOT_IN_EVENT.name())));
    }

    @Test
    void update_whenTheTeamsDoNotChange_thenEnrollmentIsNotCheckedAgain() {
        // a team taken out of the event after the match was set must not block editing the match's date
        MatchesEntity upcoming = storedMatch(LocalDateTime.now().plusHours(2), "SCHEDULED");
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setHomeTeamId(upcoming.getHomeTeamId());
        request.setMatchDate(LocalDateTime.now().plusDays(1));

        matchesService.update(upcoming.getId(), request);

        verifyNoInteractions(teamsEventsRepository);
        verify(matchRepository).save(upcoming);
    }

    // ─── a result in a championship match can end the event ─────────────────────

    @Test
    void update_whenAResultIsRecordedInAChampionshipMatch_thenTheEventIsCheckedForCompletion() {
        MatchesEntity played = storedMatch(hoursAgo(3), "SCHEDULED");
        played.setStage(MatchStage.KNOCKOUT);

        matchesService.update(played.getId(), scores(2, 1));

        verify(eventCompletionService).finishEventIfChampionshipIsOver(played.getEventId());
    }

    @Test
    void update_whenAResultIsRecordedInAMatchWithoutStage_thenTheEventIsNotChecked() {
        MatchesEntity played = storedMatch(hoursAgo(3), "SCHEDULED");

        matchesService.update(played.getId(), scores(2, 1));

        verifyNoInteractions(eventCompletionService);
    }

    @Test
    void update_whenNoResultIsRecordedInAChampionshipMatch_thenTheEventIsNotChecked() {
        MatchesEntity upcoming = storedMatch(LocalDateTime.now().plusHours(2), "SCHEDULED");
        upcoming.setStage(MatchStage.KNOCKOUT);
        UpdateMatchRequest request = new UpdateMatchRequest();
        request.setLocation("Estadio Sur");

        matchesService.update(upcoming.getId(), request);

        verifyNoInteractions(eventCompletionService);
    }
}
