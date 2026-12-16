package com.platform.backend.modules.teams.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanOverageService;
import com.platform.backend.modules.events.domain.entities.CategoriesEntity;
import com.platform.backend.modules.events.domain.entities.EventsCategoriesEntity;
import com.platform.backend.modules.events.domain.entities.EventsEntity;
import com.platform.backend.modules.events.domain.enums.EventStatus;
import com.platform.backend.modules.events.domain.irepositories.IEventRepository;
import com.platform.backend.modules.events.domain.irepositories.IEventsCategoriesRepository;
import com.platform.backend.modules.matches.domain.irepositories.IMatchRepository;
import com.platform.backend.modules.teams.application.mappers.TeamsEventsMapper;
import com.platform.backend.modules.teams.domain.entities.TeamsEntity;
import com.platform.backend.modules.teams.domain.entities.TeamsEventsEntity;
import com.platform.backend.modules.teams.domain.enums.TeamStatus;
import com.platform.backend.modules.teams.domain.exception.TeamError;
import com.platform.backend.modules.teams.domain.exception.TeamEventError;
import com.platform.backend.modules.teams.domain.irepositories.ITeamRepository;
import com.platform.backend.modules.teams.domain.irepositories.ITeamsEventsRepository;
import com.platform.backend.modules.teams.presentation.requests.CreateTeamsEventsRequest.CreateTeamsEventsRequest;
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
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Enrolling a team in an event: an inactive team receives nothing new, and the event has to take it (it is open, has
 * room, the team is not already in it and, if it is restricted, its category is one of the allowed ones).
 */
@ExtendWith(MockitoExtension.class)
class TeamsEventsServiceTest {

    @Mock private IPlanOverageService planOverageService;
    @Mock private ITeamsEventsRepository teamsEventsRepository;
    @Mock private ITeamRepository teamRepository;
    @Mock private IEventRepository eventRepository;
    @Mock private IEventsCategoriesRepository eventsCategoriesRepository;
    @Mock private IMatchRepository matchRepository;
    @Mock private com.platform.backend.modules.billing.application.iservices.IPlanLimitsService planLimitsService;
    @Mock private TeamsEventsMapper teamsEventsMapper;

    @InjectMocks
    private TeamsEventsService teamsEventsService;

    private TeamsEntity team;
    private EventsEntity event;
    private CreateTeamsEventsRequest request;

    @BeforeEach
    void setUp() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        team = new TeamsEntity();
        team.setId(UUID.randomUUID());
        team.setName("Tigres");
        team.setCategoryId(UUID.randomUUID());
        event = new EventsEntity();
        event.setId(UUID.randomUUID());
        request = new CreateTeamsEventsRequest();
        request.setTeamId(team.getId());
        request.setEventId(event.getId());
        when(teamRepository.findActiveById(team.getId())).thenReturn(Optional.of(team));
        when(eventRepository.findActiveById(event.getId())).thenReturn(Optional.of(event));
    }

    @AfterEach
    void clearSecurityContext() {
        TenantTestSupport.actAsNobody();
    }

    @Test
    void create_whenTheTeamIsActive_thenItIsEnrolled() {
        when(teamsEventsRepository.save(any(TeamsEventsEntity.class))).thenAnswer(call -> call.getArgument(0));

        teamsEventsService.create(request);

        verify(teamsEventsRepository).save(any(TeamsEventsEntity.class));
    }

    @Test
    void create_whenTheTeamIsInactive_thenItIsRefusedWithTheCodeAndNothingIsSaved() {
        team.setStatus(TeamStatus.INACTIVE.name());

        assertThatThrownBy(() -> teamsEventsService.create(request))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(TeamError.TEAM_INACTIVE.name());

        verify(teamsEventsRepository, never()).save(any());
    }

    @Test
    void create_whenTheTeamIsAlreadyEnrolled_thenItIsRefusedOnTheTeamField() {
        when(teamsEventsRepository.existsActiveByTeamIdAndEventId(team.getId(), event.getId())).thenReturn(true);

        assertRefused("teamId", TeamEventError.TEAM_ALREADY_REGISTERED);
    }

    @Test
    void create_whenTheEventIsFinished_thenItIsRefusedOnTheEventField() {
        event.setStatus(EventStatus.FINISHED.name());

        assertRefused("eventId", TeamEventError.EVENT_NOT_OPEN);
    }

    @Test
    void create_whenTheEventIsCancelled_thenItIsRefusedOnTheEventField() {
        event.setStatus(EventStatus.CANCELLED.name());

        assertRefused("eventId", TeamEventError.EVENT_NOT_OPEN);
    }

    @Test
    void create_whenItsDatesSayItIsOverButTheJobHasNotMovedItYet_thenItIsRefused() {
        event.setStatus(EventStatus.ACTIVE.name());
        event.setStartDate(LocalDate.now().minusDays(10));
        event.setEndDate(LocalDate.now().minusDays(1));

        assertRefused("eventId", TeamEventError.EVENT_NOT_OPEN);
    }

    @Test
    void create_whenTheChampionshipAlreadyGeneratedItsMatches_thenItIsRefusedOnTheEventField() {
        when(matchRepository.existsActiveChampionshipMatchByEventId(event.getId())).thenReturn(true);

        assertRefused("eventId", TeamEventError.CHAMPIONSHIP_ALREADY_GENERATED);
    }

    @Test
    void create_whenTheEventAlreadyHasItsMaximumOfTeams_thenItIsRefusedOnTheEventField() {
        event.setMaxTeams(8);
        when(teamsEventsRepository.countActiveByEventId(event.getId())).thenReturn(8L);

        assertRefused("eventId", TeamEventError.EVENT_FULL);
    }

    @Test
    void create_whenTheEventStillHasRoom_thenTheTeamIsEnrolled() {
        event.setMaxTeams(8);
        when(teamsEventsRepository.countActiveByEventId(event.getId())).thenReturn(7L);
        when(teamsEventsRepository.save(any(TeamsEventsEntity.class))).thenAnswer(call -> call.getArgument(0));

        teamsEventsService.create(request);

        verify(teamsEventsRepository).save(any(TeamsEventsEntity.class));
    }

    @Test
    void create_whenTheEventIsOpenOnlyToOtherCategories_thenItIsRefusedOnTheTeamField() {
        when(eventsCategoriesRepository.findAllActiveByEventId(event.getId()))
                .thenReturn(List.of(allowedCategory(UUID.randomUUID())));

        assertRefused("teamId", TeamEventError.TEAM_CATEGORY_NOT_ALLOWED);
    }

    @Test
    void create_whenTheEventIsOpenToTheCategoryOfTheTeam_thenItIsEnrolled() {
        when(eventsCategoriesRepository.findAllActiveByEventId(event.getId()))
                .thenReturn(List.of(allowedCategory(UUID.randomUUID()), allowedCategory(team.getCategoryId())));
        when(teamsEventsRepository.save(any(TeamsEventsEntity.class))).thenAnswer(call -> call.getArgument(0));

        teamsEventsService.create(request);

        verify(teamsEventsRepository).save(any(TeamsEventsEntity.class));
    }

    @Test
    void create_whenTheEventChoseNoCategories_thenItIsOpenToEveryTeam() {
        when(eventsCategoriesRepository.findAllActiveByEventId(event.getId())).thenReturn(List.of());
        when(teamsEventsRepository.save(any(TeamsEventsEntity.class))).thenAnswer(call -> call.getArgument(0));

        teamsEventsService.create(request);

        verify(teamsEventsRepository).save(any(TeamsEventsEntity.class));
    }

    private void assertRefused(String field, TeamEventError code) {
        assertThatThrownBy(() -> teamsEventsService.create(request))
                .isInstanceOfSatisfying(FieldValidationException.class,
                        refusal -> assertThat(refusal.getFieldErrors()).isEqualTo(Map.of(field, code.name())));
        verify(teamsEventsRepository, never()).save(any());
    }

    private EventsCategoriesEntity allowedCategory(UUID categoryId) {
        CategoriesEntity category = new CategoriesEntity();
        category.setId(categoryId);
        EventsCategoriesEntity allowed = new EventsCategoriesEntity();
        allowed.setCategory(category);
        return allowed;
    }
}
