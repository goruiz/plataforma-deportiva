package com.platform.backend.modules.events.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanOverageService;
import com.platform.backend.modules.events.application.mappers.EventMapper;
import com.platform.backend.modules.events.domain.entities.EventsEntity;
import com.platform.backend.modules.events.domain.enums.EventStatus;
import com.platform.backend.modules.events.domain.exception.EventError;
import com.platform.backend.modules.events.domain.irepositories.IEventFormatRepository;
import com.platform.backend.modules.events.domain.irepositories.IEventRepository;
import com.platform.backend.modules.events.domain.irepositories.IEventTypeRepository;
import com.platform.backend.modules.events.domain.irepositories.IEventsSportComplexesRepository;
import com.platform.backend.modules.events.presentation.requests.CreateEventRequest.CreateEventRequest;
import com.platform.backend.modules.events.presentation.requests.UpdateEventRequest.UpdateEventRequest;
import com.platform.backend.modules.events.presentation.responses.EventResponse.EventResponse;
import com.platform.backend.modules.matches.domain.irepositories.IMatchRepository;
import com.platform.backend.modules.sportcomplexes.domain.irepositories.ISportComplexRepository;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import com.platform.backend.shared.infraestructure.tenancy.TenantTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The status of an event follows its dates (the status job calls {@code advanceStatuses}), an explicit status is
 * validated and respected, and the team limits (minimum and maximum) have to be in order.
 */
@ExtendWith(MockitoExtension.class)
class EventsServiceStatusTest {

    @Mock private IPlanOverageService planOverageService;
    @Mock private IEventRepository eventRepository;
    @Mock private IEventTypeRepository eventTypeRepository;
    @Mock private IEventFormatRepository eventFormatRepository;
    @Mock private IMatchRepository matchRepository;
    @Mock private com.platform.backend.modules.billing.application.iservices.IPlanLimitsService planLimitsService;
    @Mock private IEventsSportComplexesRepository eventsSportComplexesRepository;
    @Mock private ISportComplexRepository sportComplexRepository;
    @Mock private EventMapper eventMapper;

    @InjectMocks
    private EventsService eventsService;

    private final LocalDate today = LocalDate.now();

    @BeforeEach
    void setUp() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID(), UUID.randomUUID());
        lenient().when(eventRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(eventMapper.toResponse(any(EventsEntity.class))).thenAnswer(invocation -> {
            EventsEntity source = invocation.getArgument(0);
            EventResponse response = new EventResponse();
            response.setId(source.getId());
            response.setStatus(source.getStatus());
            return response;
        });
    }

    @AfterEach
    void clearSecurityContext() {
        TenantTestSupport.actAsNobody();
    }

    private EventsEntity eventWith(String status, LocalDate start, LocalDate end) {
        EventsEntity event = new EventsEntity();
        event.setId(UUID.randomUUID());
        event.setName("Copa " + event.getId());
        event.setStatus(status);
        event.setStartDate(start);
        event.setEndDate(end);
        return event;
    }

    private void givenTheMapperBuildsTheEvent(EventsEntity event) {
        when(eventMapper.toEntity(any(CreateEventRequest.class))).thenReturn(event);
    }

    // ─── advanceStatuses: what the periodic job does ────────────────────────────

    @Test
    void advanceStatuses_movesEachEventAsFarAsItsDatesSay() {
        EventsEntity starting = eventWith("UPCOMING", today.minusDays(1), today.plusDays(5));
        EventsEntity over = eventWith("ACTIVE", today.minusDays(10), today.minusDays(1));
        EventsEntity notYet = eventWith("UPCOMING", today.plusDays(3), today.plusDays(9));
        when(eventRepository.findAllActiveNotClosed()).thenReturn(List.of(starting, over, notYet));

        int moved = eventsService.advanceStatuses();

        assertThat(moved).isEqualTo(2);
        assertThat(starting.getStatus()).isEqualTo(EventStatus.ACTIVE.name());
        assertThat(over.getStatus()).isEqualTo(EventStatus.FINISHED.name());
        assertThat(notYet.getStatus()).isEqualTo(EventStatus.UPCOMING.name());
        verify(eventRepository).save(starting);
        verify(eventRepository).save(over);
        verify(eventRepository, never()).save(notYet);
    }

    @Test
    void advanceStatuses_whenTheStatusIsMissing_thenItIsHealedFromTheDates() {
        EventsEntity noStatus = eventWith(null, today.minusDays(1), today.plusDays(5));
        when(eventRepository.findAllActiveNotClosed()).thenReturn(List.of(noStatus));

        assertThat(eventsService.advanceStatuses()).isEqualTo(1);

        assertThat(noStatus.getStatus()).isEqualTo(EventStatus.ACTIVE.name());
    }

    @Test
    void advanceStatuses_whenNothingIsPending_thenNothingIsSaved() {
        when(eventRepository.findAllActiveNotClosed()).thenReturn(List.of());

        assertThat(eventsService.advanceStatuses()).isZero();

        verify(eventRepository, never()).save(any());
    }

    // ─── create: the status comes from the dates unless the request says one ────

    @Test
    void create_whenNoStatusIsSent_thenItIsDerivedFromTheDates() {
        EventsEntity event = eventWith(null, today.minusDays(1), today.plusDays(5));
        givenTheMapperBuildsTheEvent(event);

        EventResponse response = eventsService.create(new CreateEventRequest());

        assertThat(response.getStatus()).isEqualTo(EventStatus.ACTIVE.name());
    }

    @Test
    void create_whenTheStartIsInTheFuture_thenTheEventIsUpcoming() {
        EventsEntity event = eventWith(null, today.plusDays(7), today.plusDays(14));
        givenTheMapperBuildsTheEvent(event);

        assertThat(eventsService.create(new CreateEventRequest()).getStatus()).isEqualTo(EventStatus.UPCOMING.name());
    }

    @Test
    void create_whenAKnownStatusIsSent_thenItIsRespected() {
        EventsEntity event = eventWith(null, today.minusDays(1), today.plusDays(5));
        givenTheMapperBuildsTheEvent(event);
        CreateEventRequest request = new CreateEventRequest();
        request.setStatus(EventStatus.CANCELLED.name());

        assertThat(eventsService.create(request).getStatus()).isEqualTo(EventStatus.CANCELLED.name());
    }

    @Test
    void create_whenTheStatusIsUnknown_thenRejectedOnTheStatusFieldWithoutSaving() {
        CreateEventRequest request = new CreateEventRequest();
        request.setStatus("PAUSED");

        assertThatThrownBy(() -> eventsService.create(request))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("status", EventError.INVALID_STATUS.name())));

        verify(eventRepository, never()).save(any());
    }

    // ─── update: an unknown status is refused, an explicit one wins ─────────────

    @Test
    void update_whenTheStatusIsUnknown_thenRejectedOnTheStatusFieldWithoutSaving() {
        EventsEntity event = eventWith("ACTIVE", today, today.plusDays(5));
        when(eventRepository.findActiveById(event.getId())).thenReturn(Optional.of(event));
        UpdateEventRequest request = new UpdateEventRequest();
        request.setStatus("PAUSED");

        assertThatThrownBy(() -> eventsService.update(event.getId(), request))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors()).containsOnly(entry("status", EventError.INVALID_STATUS.name())));

        verify(eventRepository, never()).save(any());
    }

    // ─── the limits of teams ────────────────────────────────────────────────────

    @Test
    void create_whenTheMinimumOfTeamsIsAboveTheMaximum_thenRejectedOnTheMaxTeamsField() {
        CreateEventRequest request = new CreateEventRequest();
        request.setMinTeams(8);
        request.setMaxTeams(4);

        assertThatThrownBy(() -> eventsService.create(request))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors())
                                .containsOnly(entry("maxTeams", EventError.MIN_TEAMS_ABOVE_MAX_TEAMS.name())));

        verify(eventRepository, never()).save(any());
    }

    @Test
    void create_whenTheLimitsAreInOrderOrOnlyOneIsSet_thenTheEventIsSaved() {
        EventsEntity event = eventWith(null, today.plusDays(7), today.plusDays(14));
        givenTheMapperBuildsTheEvent(event);
        CreateEventRequest request = new CreateEventRequest();
        request.setMinTeams(4);
        request.setMaxTeams(4);

        eventsService.create(request);

        verify(eventRepository).save(event);
    }

    @Test
    void update_whenTheResultingLimitsAreOutOfOrder_thenRejectedOnTheMaxTeamsField() {
        // the mapper is a mock, so what the update leaves on the event is what the check must judge
        EventsEntity event = eventWith("UPCOMING", today.plusDays(7), today.plusDays(14));
        event.setMinTeams(10);
        event.setMaxTeams(6);
        when(eventRepository.findActiveById(event.getId())).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventsService.update(event.getId(), new UpdateEventRequest()))
                .isInstanceOfSatisfying(FieldValidationException.class, exception ->
                        assertThat(exception.getFieldErrors())
                                .containsOnly(entry("maxTeams", EventError.MIN_TEAMS_ABOVE_MAX_TEAMS.name())));

        verify(eventRepository, never()).save(any());
    }
}
