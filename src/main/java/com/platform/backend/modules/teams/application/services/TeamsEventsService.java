package com.platform.backend.modules.teams.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanOverageService;
import com.platform.backend.modules.billing.application.iservices.IPlanLimitsService;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.events.domain.entities.EventsCategoriesEntity;
import com.platform.backend.modules.events.domain.entities.EventsEntity;
import com.platform.backend.modules.events.domain.enums.EventStatus;
import com.platform.backend.modules.events.domain.irepositories.IEventRepository;
import com.platform.backend.modules.events.domain.irepositories.IEventsCategoriesRepository;
import com.platform.backend.modules.matches.domain.irepositories.IMatchRepository;
import com.platform.backend.modules.teams.application.iservices.ITeamsEventsService;
import com.platform.backend.modules.teams.application.mappers.TeamsEventsMapper;
import com.platform.backend.modules.teams.domain.entities.TeamsEntity;
import com.platform.backend.modules.teams.domain.entities.TeamsEventsEntity;
import com.platform.backend.modules.teams.domain.exception.TeamEventError;
import com.platform.backend.modules.teams.domain.irepositories.ITeamRepository;
import com.platform.backend.modules.teams.domain.irepositories.ITeamsEventsRepository;
import com.platform.backend.modules.teams.presentation.requests.CreateTeamsEventsRequest.CreateTeamsEventsRequest;
import com.platform.backend.modules.teams.presentation.responses.TeamsEventsResponse.TeamsEventsResponse;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import com.platform.backend.shared.infraestructure.security.CreatorAccess;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
@RequiredArgsConstructor
public class TeamsEventsService implements ITeamsEventsService {

    private static final String TEAM_FIELD = "teamId";
    private static final String EVENT_FIELD = "eventId";

    private final IPlanOverageService planOverageService;
    private final ITeamsEventsRepository teamsEventsRepository;
    private final ITeamRepository teamRepository;
    private final IEventRepository eventRepository;
    private final IEventsCategoriesRepository eventsCategoriesRepository;
    private final IMatchRepository matchRepository;
    private final IPlanLimitsService planLimitsService;
    private final TeamsEventsMapper teamsEventsMapper;

    @Override
    public List<TeamsEventsResponse> getAll() {
        return teamsEventsRepository.findAllActive()
                .stream()
                .map(teamsEventsMapper::toResponse)
                .toList();
    }

    @Override
    public List<TeamsEventsResponse> getByEventId(UUID eventId) {
        Set<UUID> lockedRegistrations = planOverageService.lockedRegistrationIds(eventId);
        return teamsEventsRepository.findAllActiveByEventId(eventId)
                .stream()
                .map(teamsEventsMapper::toResponse)
                .peek(response -> response.setLockedByPlan(lockedRegistrations.contains(response.getId())))
                .toList();
    }

    @Override
    public TeamsEventsResponse getById(UUID id) {
        TeamsEventsEntity teamsEvents = teamsEventsRepository.findActiveById(id)
                .orElseThrow(() -> new EntityNotFoundException("Team-event assignment not found with id: " + id));
        return teamsEventsMapper.toResponse(teamsEvents);
    }

    /**
     * Enrolls a team in an event. Besides who may do it and that the team is active, the event has to take it: it is not
     * over, the championship has not generated its matches yet, it has room and, if it is open only to some categories,
     * the team's is one of them. A team is enrolled once (a unique index guarantees it for two simultaneous requests).
     */
    @Override
    public TeamsEventsResponse create(CreateTeamsEventsRequest request) {
        planOverageService.requireEventNotLocked(request.getEventId());
        TeamsEntity team = teamRepository.findActiveById(request.getTeamId())
                .orElseThrow(() -> new EntityNotFoundException("Team not found with id: " + request.getTeamId()));
        EventsEntity event = eventRepository.findActiveById(request.getEventId())
                .orElseThrow(() -> new EntityNotFoundException("Event not found with id: " + request.getEventId()));
        CreatorAccess.requireAdminOrCreator(event.getCreatedBy());
        team.requireActive();
        requireTeamWithinPlan(team);
        requireTeamNotEnrolled(team, event);
        requireEventIsOpen(event);
        requireEventHasRoom(event);
        requireRoomInPlan(event);
        requireTeamCategoryAllowed(team, event);

        TeamsEventsEntity teamsEvents = new TeamsEventsEntity();
        teamsEvents.setTeam(team);
        teamsEvents.setEvent(event);

        return teamsEventsMapper.toResponse(teamsEventsRepository.save(teamsEvents));
    }

    @Override
    public void delete(UUID id) {
        TeamsEventsEntity teamsEvents = teamsEventsRepository.findActiveById(id)
                .orElseThrow(() -> new EntityNotFoundException("Team-event assignment not found with id: " + id));
        requireAdminOrEventCreator(teamsEvents);
        teamsEvents.setDeletedAt(LocalDateTime.now());
        teamsEventsRepository.delete(teamsEvents);
    }

    @Override
    public void hardDelete(UUID id) {
        TeamsEventsEntity teamsEvents = teamsEventsRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Team-event assignment not found with id: " + id));
        requireAdminOrEventCreator(teamsEvents);
        teamsEventsRepository.hardDelete(teamsEvents);
    }

    /** Whoever manages an event decides which teams are in it. */
    private void requireAdminOrEventCreator(TeamsEventsEntity teamsEvents) {
        CreatorAccess.requireAdminOrCreator(teamsEvents.getEvent().getCreatedBy());
    }

    private void requireTeamWithinPlan(TeamsEntity team) {
        if (planOverageService.lockedTeamIds(team.getOrganizationId()).contains(team.getId())) {
            throw new IllegalStateException(PlanFeature.MAX_TEAMS.refusal().name());
        }
    }

    private void requireTeamNotEnrolled(TeamsEntity team, EventsEntity event) {
        if (teamsEventsRepository.existsActiveByTeamIdAndEventId(team.getId(), event.getId())) {
            throw new FieldValidationException(TEAM_FIELD, TeamEventError.TEAM_ALREADY_REGISTERED.name());
        }
    }

    /**
     * Over, for an event, is what its status says or what its dates say if the periodic job has not moved it yet; and a
     * championship that already generated matches is fixed (an added team would be missing from them). An event that
     * schedules its matches with the automatic calendar, not the championship, can regenerate it, so it stays open.
     */
    private void requireEventIsOpen(EventsEntity event) {
        EventStatus status = EventStatus.advance(event.getStatus(), event.getStartDate(), event.getEndDate(), LocalDate.now());
        if (status.isClosed()) {
            throw new FieldValidationException(EVENT_FIELD, TeamEventError.EVENT_NOT_OPEN.name());
        }
        if (matchRepository.existsActiveChampionshipMatchByEventId(event.getId())) {
            throw new FieldValidationException(EVENT_FIELD, TeamEventError.CHAMPIONSHIP_ALREADY_GENERATED.name());
        }
    }

    private void requireEventHasRoom(EventsEntity event) {
        Integer maxTeams = event.getMaxTeams();
        if (maxTeams != null && teamsEventsRepository.countActiveByEventId(event.getId()) >= maxTeams) {
            throw new FieldValidationException(EVENT_FIELD, TeamEventError.EVENT_FULL.name());
        }
    }

    /** The Free plan of the event's organization allows a few teams per event; Pro, and the owner's own events, have no limit. */
    private void requireRoomInPlan(EventsEntity event) {
        planLimitsService.requireCanEnrollTeam(event.getOrganizationId(),
                () -> teamsEventsRepository.countActiveByEventId(event.getId()));
    }

    /** An event with no categories chosen is open to every team. */
    private void requireTeamCategoryAllowed(TeamsEntity team, EventsEntity event) {
        List<EventsCategoriesEntity> allowedCategories = eventsCategoriesRepository.findAllActiveByEventId(event.getId());
        boolean isRestricted = !allowedCategories.isEmpty();
        boolean isAllowed = allowedCategories.stream()
                .anyMatch(allowed -> allowed.getCategory().getId().equals(team.getCategoryId()));
        if (isRestricted && !isAllowed) {
            throw new FieldValidationException(TEAM_FIELD, TeamEventError.TEAM_CATEGORY_NOT_ALLOWED.name());
        }
    }
}
