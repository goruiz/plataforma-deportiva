package com.platform.backend.modules.events.application.services;

import com.platform.backend.modules.events.application.iservices.IEventsService;
import com.platform.backend.modules.events.application.mappers.EventMapper;
import com.platform.backend.modules.events.domain.entities.EventFormatsEntity;
import com.platform.backend.modules.events.domain.entities.EventTypesEntity;
import com.platform.backend.modules.events.domain.entities.EventsEntity;
import com.platform.backend.modules.events.domain.entities.EventsSportComplexesEntity;
import com.platform.backend.modules.billing.application.iservices.IPlanLimitsService;
import com.platform.backend.modules.billing.application.iservices.IPlanOverageService;
import com.platform.backend.modules.billing.domain.enums.PlanCapability;
import com.platform.backend.modules.events.domain.enums.EventFormatStructure;
import com.platform.backend.modules.events.domain.enums.EventStatus;
import com.platform.backend.shared.domain.tenancy.TenantScope;
import com.platform.backend.shared.infraestructure.tenancy.CurrentTenant;
import com.platform.backend.modules.events.domain.filters.EventListFilter;
import com.platform.backend.modules.events.domain.exception.EventError;
import com.platform.backend.modules.events.domain.irepositories.IEventFormatRepository;
import com.platform.backend.modules.events.domain.irepositories.IEventRepository;
import com.platform.backend.modules.events.domain.irepositories.IEventTypeRepository;
import com.platform.backend.modules.events.domain.irepositories.IEventsSportComplexesRepository;
import com.platform.backend.modules.matches.domain.irepositories.IMatchRepository;
import com.platform.backend.modules.sportcomplexes.domain.irepositories.ISportComplexRepository;
import com.platform.backend.modules.events.presentation.requests.CreateEventRequest.CreateEventRequest;
import com.platform.backend.modules.events.presentation.requests.UpdateEventRequest.UpdateEventRequest;
import com.platform.backend.modules.events.presentation.responses.EventResponse.EventResponse;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.domain.pagination.PageResult;
import com.platform.backend.shared.domain.utils.SoftDeleteHelper;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import com.platform.backend.shared.infraestructure.security.CreatorAccess;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EventsService implements IEventsService {

    private static final String ID_EVENT_FORMAT_FIELD = "idEventFormat";
    private static final String STATUS_FIELD = "status";
    private static final String MAX_TEAMS_FIELD = "maxTeams";
    private static final String SPORT_COMPLEX_IDS_FIELD = "sportComplexIds";

    private final IEventRepository eventRepository;
    private final IEventTypeRepository eventTypeRepository;
    private final IEventFormatRepository eventFormatRepository;
    private final IMatchRepository matchRepository;
    private final IEventsSportComplexesRepository eventsSportComplexesRepository;
    private final ISportComplexRepository sportComplexRepository;
    private final IPlanLimitsService planLimitsService;
    private final IPlanOverageService planOverageService;
    private final EventMapper eventMapper;

    /**
     * The event type given to an event created without one (the admin panel's events). The mobile app lists events by
     * type, so without it an event created in the panel would not show up there. Empty: they get none.
     */
    @Value("${app.events.default-event-type-id:}")
    private String defaultEventTypeId;

    @Transactional(readOnly = true)
    @Override
    public List<EventResponse> getAll() {
        return toResponses(eventRepository.findAllActive());
    }

    @Transactional(readOnly = true)
    @Override
    public PageResult<EventResponse> search(EventListFilter filter, PageQuery pageQuery) {
        if (filter.status() != null && !EventStatus.isValid(filter.status())) {
            throw new FieldValidationException(STATUS_FIELD, EventError.INVALID_STATUS.name());
        }
        PageResult<EventResponse> page = eventRepository.findActivePage(filter, pageQuery).map(eventMapper::toResponse);
        attachSportComplexIds(page.content());
        flagLockedByPlan(page.content());
        return page;
    }

    @Transactional(readOnly = true)
    @Override
    public EventResponse getById(UUID id) {
        EventsEntity event = eventRepository.findActiveById(id)
                .orElseThrow(() -> new EntityNotFoundException("Event not found with id: " + id));
        return toResponse(event);
    }

    @Transactional
    @Override
    public EventResponse create(CreateEventRequest request) {
        if (request.getName() != null && eventRepository.existsByName(request.getName())) {
            throw new DataIntegrityViolationException("Event name already exists");
        }
        requireKnownStatusIfSent(request.getStatus());
        requireTeamLimitsInOrder(request.getMinTeams(), request.getMaxTeams());
        Set<UUID> sportComplexIds = distinctIds(request.getSportComplexIds());
        requireActiveSportComplexes(sportComplexIds);
        EventsEntity event = eventMapper.toEntity(request);
        event.setStatus(statusOfNewEvent(request.getStatus(), event));
        requireRoomInPlan(event);
        event.setEventType(resolveEventTypeForNewEvent(request.getIdEventType()));
        if (request.getIdEventFormat() != null) {
            EventFormatsEntity format = findActiveEventFormat(request.getIdEventFormat());
            requireFormatInPlan(format, organizationOfCaller());
            event.setEventFormat(format);
        }
        EventsEntity saved = eventRepository.save(event);
        replaceSportComplexes(saved.getId(), sportComplexIds);
        return toResponse(saved);
    }

    @Transactional
    @Override
    public EventResponse update(UUID id, UpdateEventRequest request) {
        EventsEntity event = eventRepository.findActiveById(id)
                .orElseThrow(() -> new EntityNotFoundException("Event not found with id: " + id));
        CreatorAccess.requireAdminOrCreator(event.getCreatedBy());
        requireKnownStatusIfSent(request.getStatus());
        requireRoomWhenReopening(event, request.getStatus());
        eventMapper.updateEntity(event, request);
        requireTeamLimitsInOrder(event.getMinTeams(), event.getMaxTeams());
        if (request.getIdEventType() != null) {
            EventTypesEntity eventType = eventTypeRepository.findActiveById(request.getIdEventType())
                    .orElseThrow(() -> new EntityNotFoundException("Event type not found with id: " + request.getIdEventType()));
            event.setEventType(eventType);
        }
        if (request.getIdEventFormat() != null) {
            changeFormat(event, findActiveEventFormat(request.getIdEventFormat()));
        }
        if (request.getSportComplexIds() != null) {
            Set<UUID> sportComplexIds = distinctIds(request.getSportComplexIds());
            requireActiveSportComplexes(sportComplexIds);
            replaceSportComplexes(event.getId(), sportComplexIds);
        }
        return toResponse(eventRepository.save(event));
    }

    @Transactional(readOnly = true)
    @Override
    public List<EventResponse> getByEventTypeId(UUID eventTypeId) {
        eventTypeRepository.findActiveById(eventTypeId)
                .orElseThrow(() -> new EntityNotFoundException("Event type not found with id: " + eventTypeId));
        return toResponses(eventRepository.findAllActiveByEventTypeId(eventTypeId));
    }

    @Transactional(readOnly = true)
    @Override
    public List<EventResponse> getByEventTypeIdAndCreatedBy(UUID eventTypeId, UUID createdBy) {
        eventTypeRepository.findActiveById(eventTypeId)
                .orElseThrow(() -> new EntityNotFoundException("Event type not found with id: " + eventTypeId));
        return toResponses(eventRepository.findAllActiveByEventTypeIdAndCreatedBy(eventTypeId, createdBy));
    }

    @Override
    public void delete(UUID id) {
        EventsEntity event = eventRepository.findActiveById(id)
                .orElseThrow(() -> new EntityNotFoundException("Event not found with id: " + id));
        CreatorAccess.requireAdminOrCreator(event.getCreatedBy());
        SoftDeleteHelper.prepareForDeletion(event);
        eventRepository.delete(event);
    }

    @Override
    public void hardDelete(UUID id) {
        EventsEntity event = eventRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Event not found with id: " + id));
        CreatorAccess.requireAdminOrCreator(event.getCreatedBy());
        eventRepository.hardDelete(event);
    }

    @Transactional
    @Override
    public int advanceStatuses() {
        LocalDate today = LocalDate.now();
        int moved = 0;
        for (EventsEntity event : eventRepository.findAllActiveNotClosed()) {
            EventStatus reached = EventStatus.advance(event.getStatus(), event.getStartDate(), event.getEndDate(), today);
            if (!reached.name().equals(event.getStatus())) {
                event.setStatus(reached.name());
                eventRepository.save(event);
                moved++;
            }
        }
        return moved;
    }

    /** No state means "not decided": the one sent has to be a real one, and a missing one is left to the dates. */
    private void requireKnownStatusIfSent(String status) {
        if (status != null && !EventStatus.isValid(status)) {
            throw new FieldValidationException(STATUS_FIELD, EventError.INVALID_STATUS.name());
        }
    }

    /** What the client chose, or else what the dates say, so an event never starts without a state. */
    /**
     * The Free plan allows a few events that are not over at the same time; only one that would be upcoming or ongoing counts.
     * Whoever has no organization (the platform owner) is never limited.
     */
    private void requireRoomInPlan(EventsEntity event) {
        EventStatus status = EventStatus.parse(event.getStatus()).orElse(EventStatus.UPCOMING);
        if (!status.isClosed()) {
            requireRoomForOngoingEvent();
        }
    }

    /**
     * A finished or cancelled event does not use the plan, so bringing one back to upcoming or active is the same as
     * creating one: it needs room. Checked before the update is applied, or the count would already include it.
     */
    private void requireRoomWhenReopening(EventsEntity event, String requestedStatus) {
        boolean wasClosed = EventStatus.parse(event.getStatus()).map(EventStatus::isClosed).orElse(false);
        boolean willBeOngoing = EventStatus.parse(requestedStatus).map(status -> !status.isClosed()).orElse(false);
        if (wasClosed && willBeOngoing) {
            requireRoomForOngoingEvent();
        }
    }

    private void requireRoomForOngoingEvent() {
        UUID organizationId = organizationOfCaller();
        if (organizationId == null) {
            return;
        }
        planLimitsService.requireCanCreateEvent(organizationId,
                () -> eventRepository.countOngoingByOrganizationId(organizationId));
    }

    /** The organization whose plan rules what the caller creates; none for the platform owner, who is never limited. */
    private UUID organizationOfCaller() {
        TenantScope scope = CurrentTenant.scope();
        return scope.restricted() ? scope.organizationId() : null;
    }

    /** Only a plan that includes the advanced formats can pick a structure other than league or knockout. */
    private void requireFormatInPlan(EventFormatsEntity format, UUID organizationId) {
        EventFormatStructure structure = format.getStructure();
        if (structure != null && structure.isAdvanced()) {
            planLimitsService.requireCapability(organizationId, PlanCapability.ADVANCED_FORMATS);
        }
    }

    private String statusOfNewEvent(String requestedStatus, EventsEntity event) {
        if (requestedStatus != null) {
            return requestedStatus;
        }
        return EventStatus.ofDates(event.getStartDate(), event.getEndDate(), LocalDate.now()).name();
    }

    private void requireTeamLimitsInOrder(Integer minTeams, Integer maxTeams) {
        if (minTeams != null && maxTeams != null && minTeams > maxTeams) {
            throw new FieldValidationException(MAX_TEAMS_FIELD, EventError.MIN_TEAMS_ABOVE_MAX_TEAMS.name());
        }
    }

    /** The type the client asked for; with none, the configured default one (or none if it is not configured). */
    private EventTypesEntity resolveEventTypeForNewEvent(UUID requestedTypeId) {
        if (requestedTypeId != null) {
            return eventTypeRepository.findActiveById(requestedTypeId)
                    .orElseThrow(() -> new EntityNotFoundException("Event type not found with id: " + requestedTypeId));
        }
        if (!StringUtils.hasText(defaultEventTypeId)) {
            return null;
        }
        return eventTypeRepository.findActiveById(UUID.fromString(defaultEventTypeId)).orElse(null);
    }

    /** Matches generated for a phase only make sense for the format that generated them, so the format is then fixed. */
    private void changeFormat(EventsEntity event, EventFormatsEntity newFormat) {
        boolean isAnotherFormat = event.getEventFormat() == null || !event.getEventFormat().getId().equals(newFormat.getId());
        if (isAnotherFormat && hasChampionshipMatches(event.getId())) {
            throw new FieldValidationException(ID_EVENT_FORMAT_FIELD, EventError.FORMAT_LOCKED_BY_CHAMPIONSHIP.name());
        }
        if (isAnotherFormat) {
            requireFormatInPlan(newFormat, event.getOrganizationId());
        }
        event.setEventFormat(newFormat);
    }

    private boolean hasChampionshipMatches(UUID eventId) {
        return matchRepository.existsActiveChampionshipMatchByEventId(eventId);
    }

    // ------------------------------------------------------------------ complexes of the event

    private static Set<UUID> distinctIds(List<UUID> ids) {
        return ids == null ? Set.of() : new LinkedHashSet<>(ids);
    }

    /** A complex the caller cannot see counts as missing: the repository only returns the ones of their organization. */
    private void requireActiveSportComplexes(Set<UUID> sportComplexIds) {
        boolean anyMissing = sportComplexIds.stream().anyMatch(id -> sportComplexRepository.findActiveById(id).isEmpty());
        if (anyMissing) {
            throw new FieldValidationException(SPORT_COMPLEX_IDS_FIELD, EventError.SPORT_COMPLEX_NOT_FOUND.name());
        }
    }

    /** The event ends up in exactly these complexes: the ones it no longer uses are unlinked, the new ones are linked. */
    private void replaceSportComplexes(UUID eventId, Set<UUID> wantedIds) {
        List<EventsSportComplexesEntity> currentLinks = eventsSportComplexesRepository.findAllActiveByEventId(eventId);
        Set<UUID> currentIds = currentLinks.stream().map(EventsSportComplexesEntity::getSportComplexId).collect(Collectors.toSet());

        for (EventsSportComplexesEntity link : currentLinks) {
            if (!wantedIds.contains(link.getSportComplexId())) {
                SoftDeleteHelper.prepareForDeletion(link);
                eventsSportComplexesRepository.delete(link);
            }
        }
        for (UUID wantedId : wantedIds) {
            if (!currentIds.contains(wantedId)) {
                eventsSportComplexesRepository.save(new EventsSportComplexesEntity(eventId, wantedId));
            }
        }
    }

    private EventResponse toResponse(EventsEntity event) {
        return toResponses(List.of(event)).get(0);
    }

    private List<EventResponse> toResponses(List<EventsEntity> events) {
        List<EventResponse> responses = events.stream().map(eventMapper::toResponse).toList();
        attachSportComplexIds(responses);
        flagLockedByPlan(responses);
        return responses;
    }

    /** The events the plan of their organization no longer covers; one lookup per organization, not per event. */
    private void flagLockedByPlan(List<EventResponse> responses) {
        Set<UUID> locked = planOverageService.lockedEventIdsOf(
                responses.stream().map(EventResponse::getOrganizationId).toList());
        responses.forEach(response -> response.setLockedByPlan(locked.contains(response.getId())));
    }

    /** One query for the whole list, not one per event. */
    private void attachSportComplexIds(List<EventResponse> responses) {
        if (responses.isEmpty()) {
            return;
        }
        Map<UUID, List<UUID>> idsByEvent = eventsSportComplexesRepository
                .findAllActiveByEventIds(responses.stream().map(EventResponse::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(EventsSportComplexesEntity::getEventId,
                        Collectors.mapping(EventsSportComplexesEntity::getSportComplexId, Collectors.toList())));
        responses.forEach(response -> response.setSportComplexIds(idsByEvent.getOrDefault(response.getId(), List.of())));
    }

    private EventFormatsEntity findActiveEventFormat(UUID eventFormatId) {
        return eventFormatRepository.findActiveById(eventFormatId)
                .orElseThrow(() -> new EntityNotFoundException("Event format not found with id: " + eventFormatId));
    }
}
