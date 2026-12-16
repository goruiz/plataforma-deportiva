package com.platform.backend.modules.matches.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanOverageService;
import com.platform.backend.modules.courts.domain.irepositories.ICourtRepository;
import com.platform.backend.modules.events.domain.irepositories.IEventRepository;
import com.platform.backend.modules.matches.application.iservices.IEventCompletionService;
import com.platform.backend.modules.matches.application.iservices.IMatchTimingService;
import com.platform.backend.modules.matches.application.iservices.IMatchesService;
import com.platform.backend.modules.matches.application.mappers.MatchMapper;
import com.platform.backend.modules.matches.domain.entities.MatchesEntity;
import com.platform.backend.modules.matches.domain.enums.MatchStatus;
import com.platform.backend.modules.matches.domain.exception.MatchError;
import com.platform.backend.modules.matches.domain.irepositories.IMatchDisputeRepository;
import com.platform.backend.modules.matches.domain.irepositories.IMatchRepository;
import com.platform.backend.modules.matches.presentation.requests.CreateMatchRequest.CreateMatchRequest;
import com.platform.backend.modules.matches.presentation.requests.RescheduleDateRequest.RescheduleDateRequest;
import com.platform.backend.modules.matches.presentation.requests.RescheduleMatchRequest.RescheduleMatchRequest;
import com.platform.backend.modules.matches.presentation.requests.UpdateMatchRequest.UpdateMatchRequest;
import com.platform.backend.modules.matches.presentation.responses.MatchResponse.MatchResponse;
import com.platform.backend.modules.players.domain.entities.PlayersEntity;
import com.platform.backend.modules.players.domain.irepositories.IPlayerRepository;
import com.platform.backend.modules.players.domain.irepositories.ITeamMemberRepository;
import com.platform.backend.modules.teams.domain.irepositories.ITeamRepository;
import com.platform.backend.modules.teams.domain.irepositories.ITeamsEventsRepository;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import com.platform.backend.shared.infraestructure.security.CreatorAccess;
import com.platform.backend.shared.infraestructure.security.CurrentCaller;
import com.platform.backend.shared.infraestructure.tenancy.TenantReferences;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MatchesService implements IMatchesService {

    private static final String HOME_SCORE_FIELD = "homeScore";
    private static final String AWAY_SCORE_FIELD = "awayScore";
    private static final String EVENT_FIELD = "eventId";
    private static final String HOME_TEAM_FIELD = "homeTeamId";
    private static final String AWAY_TEAM_FIELD = "awayTeamId";
    private static final String COURT_FIELD = "courtId";

    private final IPlanOverageService planOverageService;
    private final IMatchRepository matchRepository;
    private final IMatchTimingService matchTimingService;
    private final IEventRepository eventRepository;
    private final ITeamRepository teamRepository;
    private final ITeamsEventsRepository teamsEventsRepository;
    private final ICourtRepository courtRepository;
    private final IPlayerRepository playerRepository;
    private final ITeamMemberRepository teamMemberRepository;
    private final IMatchDisputeRepository disputeRepository;
    private final MatchResultPolicy resultPolicy;
    private final IEventCompletionService eventCompletionService;
    private final MatchMapper matchMapper;

    @Override
    public List<MatchResponse> getAll() {
        return toResponses(matchRepository.findAllActive());
    }

    @Override
    public List<MatchResponse> getByEventId(UUID eventId) {
        return toResponses(matchRepository.findAllActiveByEventId(eventId));
    }

    /** A court the caller cannot see is a 404, so the schedule of another organization's court is not readable. */
    @Override
    public List<MatchResponse> getByCourtId(UUID courtId, LocalDateTime from) {
        requireVisibleCourt(courtId);
        List<MatchesEntity> matches = from == null
                ? matchRepository.findAllActiveByCourtId(courtId)
                : matchRepository.findAllActiveByCourtIdFrom(courtId, from);
        return toResponses(matches);
    }

    @Override
    public List<MatchResponse> getByCourtIdOnDate(UUID courtId, LocalDate date) {
        requireVisibleCourt(courtId);
        return toResponses(matchRepository.findAllActiveByCourtIdAndDate(courtId, date));
    }

    /**
     * The matches of every team the caller plays for (one per organization), in every event, by date; with no player or
     * no team there is none.
     */
    @Override
    public List<MatchResponse> getMine() {
        return playerRepository.findByEmail(CurrentCaller.require().getEmail())
                .filter(player -> player.getDeletedAt() == null)
                .map(this::matchesOfTheTeamsOf)
                .orElseGet(List::of);
    }

    /** A player gets no match of an event the organization's plan no longer covers (the same refusal as the event itself). */
    private List<MatchResponse> matchesOfTheTeamsOf(PlayersEntity player) {
        Map<UUID, MatchesEntity> matchesById = new LinkedHashMap<>();
        teamMemberRepository.findAllActiveByPlayerId(player.getId()).forEach(membership ->
                matchRepository.findAllActiveByTeamId(membership.getTeam().getId())
                        .forEach(match -> matchesById.putIfAbsent(match.getId(), match)));
        Map<UUID, Boolean> lockedByEvent = new java.util.HashMap<>();
        return toResponses(matchesById.values().stream()
                .filter(match -> !lockedByEvent.computeIfAbsent(match.getEventId(), planOverageService::isEventLocked))
                .sorted(Comparator.comparing(MatchesEntity::getMatchDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList());
    }

    @Override
    public MatchResponse getById(UUID id) {
        return toResponse(findActiveOrThrow(id));
    }

    @Override
    public MatchResponse create(CreateMatchRequest request) {
        planOverageService.requireEventNotLocked(request.getEventId());
        requireAdminOrCreatorOfEvent(request.getEventId());
        validateReferencesAreVisible(request.getEventId(), request.getHomeTeamId(), request.getAwayTeamId(),
                request.getCourtId(), true);
        MatchesEntity match = matchMapper.toEntity(request);
        validateTeamsOfMatch(MatchSides.NONE, match);
        return toResponse(matchRepository.save(match));
    }

    /**
     * Once a match has started only its status and its result can change. A result (a score) can only be recorded
     * once the match is over; recording one finishes the match, unless the request says otherwise, so nobody has to
     * mark it as finished by hand. The organization's settings decide whether the result may end level and whether a
     * penalty shoot-out may settle it, and a result that changed has to be validated again.
     */
    @Override
    public MatchResponse update(UUID id, UpdateMatchRequest request) {
        MatchesEntity match = findActiveOrThrow(id);
        requireAdminOrCreatorOfEventOf(match);
        if (request.getEventId() != null) {
            requireAdminOrCreatorOfEvent(request.getEventId());
        }
        validateReferencesAreVisible(request.getEventId(), request.getHomeTeamId(), request.getAwayTeamId(),
                request.getCourtId(), false);
        validateDataIsStillEditable(match, request);
        MatchResultPolicy.Result resultBefore = MatchResultPolicy.Result.of(match);
        MatchSides sidesBefore = MatchSides.of(match);
        matchMapper.updateEntity(match, request);
        validateTeamsOfMatch(sidesBefore, match);

        if (isRecordingResult(request)) {
            validateMatchHasEnded(match, request);
            finishIfStillOpen(match, request);
            resultPolicy.enforce(match, resultBefore, LocalDateTime.now());
        }
        MatchesEntity saved = matchRepository.save(match);
        if (isRecordingResult(request)) {
            finishEventIfItsChampionshipIsOver(saved);
        }
        return toResponse(saved);
    }

    @Override
    public MatchResponse validateResult(UUID id) {
        MatchesEntity match = findActiveOrThrow(id);
        requireAdminOrCreatorOfEventOf(match);
        if (!match.hasResult()) {
            throw new IllegalStateException(MatchError.RESULT_NOT_RECORDED.name());
        }
        if (disputeRepository.existsOpenByMatchId(id)) {
            throw new IllegalStateException(MatchError.HAS_OPEN_DISPUTES.name());
        }
        match.setResultValidatedAt(LocalDateTime.now());
        match.setResultValidatedBy(CurrentCaller.require().getId());
        return toResponse(matchRepository.save(match));
    }

    @Override
    @Transactional
    public List<MatchResponse> rescheduleDate(UUID eventId, RescheduleDateRequest request) {
        requireAdminOrCreatorOfEvent(eventId);
        List<MatchesEntity> matches = matchRepository.findAllActiveByEventIdAndDate(eventId, request.getFromDate());

        if (matches.isEmpty()) {
            throw new EntityNotFoundException(
                    "No matches found for event " + eventId + " on " + request.getFromDate());
        }

        LocalDate toDate = request.getToDate();
        for (MatchesEntity match : matches) {
            if (toDate != null) {
                LocalTime time = match.getMatchDate().toLocalTime();
                match.setMatchDate(LocalDateTime.of(toDate, time));
                if ("POSTPONED".equals(match.getStatus())) {
                    match.setStatus("SCHEDULED");
                }
            } else {
                match.setStatus("POSTPONED");
            }
            matchRepository.save(match);
        }

        return toResponses(matches);
    }

    @Override
    public MatchResponse postpone(UUID id) {
        MatchesEntity match = findActiveOrThrow(id);
        requireAdminOrCreatorOfEventOf(match);

        if (Set.of("COMPLETED", "SUSPENDED").contains(match.getStatus())) {
            throw new IllegalStateException(
                "Cannot postpone a match with status: " + match.getStatus());
        }

        match.setStatus("POSTPONED");
        return toResponse(matchRepository.save(match));
    }

    @Override
    public MatchResponse suspend(UUID id) {
        MatchesEntity match = findActiveOrThrow(id);
        requireAdminOrCreatorOfEventOf(match);

        if ("COMPLETED".equals(match.getStatus())) {
            throw new IllegalStateException("Cannot suspend a completed match.");
        }

        match.setStatus("SUSPENDED");
        return toResponse(matchRepository.save(match));
    }

    @Override
    public MatchResponse rescheduleMatch(UUID id, RescheduleMatchRequest request) {
        MatchesEntity match = findActiveOrThrow(id);
        requireAdminOrCreatorOfEventOf(match);

        if (!Set.of("POSTPONED", "SUSPENDED").contains(match.getStatus())) {
            throw new IllegalStateException(
                "Only POSTPONED or SUSPENDED matches can be rescheduled. Current status: " + match.getStatus());
        }

        match.setMatchDate(request.getNewDate());
        match.setStatus("RESCHEDULED");
        return toResponse(matchRepository.save(match));
    }

    @Override
    @Transactional
    public int finishEndedMatches() {
        LocalDateTime now = LocalDateTime.now();
        return finishEnded(
                matchRepository.findAllActiveByStatusInAndStartedBy(MatchStatus.autoFinishableNames(), now), now);
    }

    @Override
    @Transactional
    public int finishEndedMatches(UUID eventId) {
        List<MatchesEntity> candidates = matchRepository.findAllActiveByEventId(eventId).stream()
                .filter(match -> MatchStatus.canFinishAutomatically(match.getStatus()))
                .toList();
        return finishEnded(candidates, LocalDateTime.now());
    }

    @Override
    public void delete(UUID id) {
        MatchesEntity match = findActiveOrThrow(id);
        requireAdminOrCreatorOfEventOf(match);
        match.setDeletedAt(LocalDateTime.now());
        matchRepository.delete(match);
    }

    @Override
    public void hardDelete(UUID id) {
        MatchesEntity match = matchRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Match not found with id: " + id));
        requireAdminOrCreatorOfEventOf(match);
        matchRepository.hardDelete(match);
    }

    private void requireVisibleCourt(UUID courtId) {
        courtRepository.findActiveById(courtId)
                .orElseThrow(() -> new EntityNotFoundException("Court not found with id: " + courtId));
    }

    private MatchesEntity findActiveOrThrow(UUID id) {
        return matchRepository.findActiveById(id)
                .orElseThrow(() -> new EntityNotFoundException("Match not found with id: " + id));
    }

    /** A match is managed by whoever manages its event; one without an event is for administrators only. */
    private void requireAdminOrCreatorOfEventOf(MatchesEntity match) {
        requireAdminOrCreatorOfEvent(match.getEventId());
    }

    private void requireAdminOrCreatorOfEvent(UUID eventId) {
        CreatorAccess.requireAdminOrCreator(eventId, eventRepository::findActiveById);
    }

    private int finishEnded(List<MatchesEntity> candidates, LocalDateTime now) {
        Map<UUID, LocalDateTime> endTimes = matchTimingService.getEndTimes(candidates);
        List<MatchesEntity> ended = candidates.stream()
                .filter(match -> !endTimes.get(match.getId()).isAfter(now))
                .toList();

        for (MatchesEntity match : ended) {
            match.setStatus(MatchStatus.FINISHED.name());
            matchRepository.save(match);
        }
        return ended.size();
    }

    /**
     * The event, teams and court of a match are plain ids, so nothing else checks them. An administrator of an
     * organization may only use their own, and a new match needs an event: without one nobody of that organization
     * would see it again.
     */
    private void validateReferencesAreVisible(UUID eventId, UUID homeTeamId, UUID awayTeamId, UUID courtId,
                                              boolean eventRequired) {
        TenantReferences.requireVisible(eventId, eventRequired, id -> eventRepository.findActiveById(id).isPresent(),
                () -> new FieldValidationException(EVENT_FIELD, MatchError.EVENT_NOT_FOUND.name()));
        TenantReferences.requireVisible(homeTeamId, false, id -> teamRepository.findActiveById(id).isPresent(),
                () -> new FieldValidationException(HOME_TEAM_FIELD, MatchError.TEAM_NOT_FOUND.name()));
        TenantReferences.requireVisible(awayTeamId, false, id -> teamRepository.findActiveById(id).isPresent(),
                () -> new FieldValidationException(AWAY_TEAM_FIELD, MatchError.TEAM_NOT_FOUND.name()));
        TenantReferences.requireVisible(courtId, false, id -> courtRepository.findActiveById(id).isPresent(),
                () -> new FieldValidationException(COURT_FIELD, MatchError.COURT_NOT_FOUND.name()));
    }

    /** Checked before the mapper overwrites the stored values: a value sent unchanged (as the mobile app does) is fine. */
    private void validateDataIsStillEditable(MatchesEntity match, UpdateMatchRequest request) {
        if (!match.hasStarted(LocalDateTime.now())) {
            return;
        }
        requestedDataChanges(match, request).entrySet().stream()
                .filter(Map.Entry::getValue)
                .findFirst()
                .ifPresent(changed -> {
                    throw new FieldValidationException(changed.getKey(), MatchError.MATCH_ALREADY_STARTED.name());
                });
    }

    /** For each data field the request may change: whether it asks for a value different from the stored one. */
    private Map<String, Boolean> requestedDataChanges(MatchesEntity match, UpdateMatchRequest request) {
        Map<String, Boolean> changes = new LinkedHashMap<>();
        changes.put(HOME_TEAM_FIELD, isChange(request.getHomeTeamId(), match.getHomeTeamId()));
        changes.put(AWAY_TEAM_FIELD, isChange(request.getAwayTeamId(), match.getAwayTeamId()));
        changes.put("matchDate", isChange(request.getMatchDate(), match.getMatchDate()));
        changes.put("location", isChange(request.getLocation(), match.getLocation()));
        changes.put(COURT_FIELD, isChange(request.getCourtId(), match.getCourtId()));
        changes.put(EVENT_FIELD, isChange(request.getEventId(), match.getEventId()));
        return changes;
    }

    /** A null means "leave as is" in an update, so only a value that differs is a change. */
    private boolean isChange(Object requested, Object stored) {
        return requested != null && !Objects.equals(requested, stored);
    }

    /** Where a match stood before an update: its event and its two teams, to tell what the update changes. */
    private record MatchSides(UUID eventId, UUID homeTeamId, UUID awayTeamId) {

        static final MatchSides NONE = new MatchSides(null, null, null);

        static MatchSides of(MatchesEntity match) {
            return new MatchSides(match.getEventId(), match.getHomeTeamId(), match.getAwayTeamId());
        }
    }

    /**
     * A team cannot play itself, and a team that plays an event has to be enrolled in it: the form only offers enrolled
     * teams but the API takes any id. Only what the request changes is checked, so a match whose team was later taken
     * out of the event can still have its date or court edited.
     */
    private void validateTeamsOfMatch(MatchSides before, MatchesEntity match) {
        UUID homeTeamId = match.getHomeTeamId();
        UUID awayTeamId = match.getAwayTeamId();
        if (homeTeamId != null && homeTeamId.equals(awayTeamId)) {
            throw new FieldValidationException(AWAY_TEAM_FIELD, MatchError.SAME_TEAM.name());
        }
        boolean eventChanged = !Objects.equals(before.eventId(), match.getEventId());
        requireTeamEnrolledIfChanged(match.getEventId(), homeTeamId, eventChanged || !Objects.equals(before.homeTeamId(), homeTeamId),
                HOME_TEAM_FIELD);
        requireTeamEnrolledIfChanged(match.getEventId(), awayTeamId, eventChanged || !Objects.equals(before.awayTeamId(), awayTeamId),
                AWAY_TEAM_FIELD);
    }

    private void requireTeamEnrolledIfChanged(UUID eventId, UUID teamId, boolean isChanged, String field) {
        boolean mustBeEnrolled = isChanged && eventId != null && teamId != null;
        if (mustBeEnrolled && !teamsEventsRepository.existsActiveByTeamIdAndEventId(teamId, eventId)) {
            throw new FieldValidationException(field, MatchError.TEAM_NOT_IN_EVENT.name());
        }
    }

    /** A result in a championship match can be the last one: then the event is over and nobody has to mark it. */
    private void finishEventIfItsChampionshipIsOver(MatchesEntity match) {
        if (match.getStage() != null && match.getEventId() != null) {
            eventCompletionService.finishEventIfChampionshipIsOver(match.getEventId());
        }
    }

    private boolean isRecordingResult(UpdateMatchRequest request) {
        return request.getHomeScore() != null || request.getAwayScore() != null
                || request.getHomePenaltyScore() != null || request.getAwayPenaltyScore() != null;
    }

    private void validateMatchHasEnded(MatchesEntity match, UpdateMatchRequest request) {
        if (!matchTimingService.hasEnded(match, LocalDateTime.now())) {
            String scoreField = request.getHomeScore() != null ? HOME_SCORE_FIELD : AWAY_SCORE_FIELD;
            throw new FieldValidationException(scoreField, MatchError.RESULT_BEFORE_MATCH_END.name());
        }
    }

    /** A status the request sets explicitly is respected; otherwise a match that was still open is finished. */
    private void finishIfStillOpen(MatchesEntity match, UpdateMatchRequest request) {
        if (request.getStatus() == null && MatchStatus.canFinishAutomatically(match.getStatus())) {
            match.setStatus(MatchStatus.FINISHED.name());
        }
    }

    private MatchResponse toResponse(MatchesEntity match) {
        return toResponses(List.of(match)).get(0);
    }

    /** Every response carries when its match ends, which needs each event's schedule config (read once per event). */
    private List<MatchResponse> toResponses(List<MatchesEntity> matches) {
        Map<UUID, LocalDateTime> endTimes = matchTimingService.getEndTimes(matches);
        Map<UUID, String> teamNames = readTeamNames(matches);
        Map<UUID, String> eventNames = readEventNames(matches);
        Map<UUID, Integer> openDisputes = disputeRepository.countOpenByMatch();
        return matches.stream().map(match -> {
            MatchResponse response = matchMapper.toResponse(match);
            response.setEndsAt(endTimes.get(match.getId()));
            response.setOpenDisputeCount(openDisputes.getOrDefault(match.getId(), 0));
            response.setHomeTeamName(teamNames.get(match.getHomeTeamId()));
            response.setAwayTeamName(teamNames.get(match.getAwayTeamId()));
            response.setEventName(eventNames.get(match.getEventId()));
            return response;
        }).toList();
    }

    /** One query for the whole list, not one per match: the teams the caller does not see simply have no name. */
    private Map<UUID, String> readTeamNames(List<MatchesEntity> matches) {
        Set<UUID> teamIds = new HashSet<>();
        matches.forEach(match -> {
            teamIds.add(match.getHomeTeamId());
            teamIds.add(match.getAwayTeamId());
        });
        teamIds.remove(null);
        if (teamIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> names = new HashMap<>();
        teamRepository.findAllActiveByIds(teamIds).forEach(team -> names.put(team.getId(), team.getName()));
        return names;
    }

    private Map<UUID, String> readEventNames(List<MatchesEntity> matches) {
        Set<UUID> eventIds = matches.stream().map(MatchesEntity::getEventId).filter(Objects::nonNull).collect(Collectors.toSet());
        // An event name is optional, and a HashMap (unlike Collectors.toMap) accepts a null value.
        Map<UUID, String> names = new HashMap<>();
        eventRepository.findAllActiveByIds(eventIds).forEach(event -> names.put(event.getId(), event.getName()));
        return names;
    }
}
