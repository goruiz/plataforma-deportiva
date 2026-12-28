package com.platform.backend.modules.teams.application.services;

import com.platform.backend.modules.events.domain.irepositories.ICategoryRepository;
import com.platform.backend.modules.teams.application.mappers.TeamMapper;
import com.platform.backend.modules.teams.domain.entities.TeamsEntity;
import com.platform.backend.modules.teams.domain.enums.TeamStatus;
import com.platform.backend.modules.teams.domain.exception.TeamError;
import com.platform.backend.modules.teams.domain.irepositories.ITeamRepository;
import com.platform.backend.modules.teams.presentation.responses.TeamJoinCodeResponse.TeamJoinCodeResponse;
import com.platform.backend.shared.domain.exception.AccessError;
import com.platform.backend.shared.domain.security.TeamAdministratorChecker;
import com.platform.backend.shared.infraestructure.tenancy.TenantTestSupport;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The code a team shares with its players: only whoever may change the team can read, replace or switch it off. */
@ExtendWith(MockitoExtension.class)
class TeamsServiceJoinCodeTest {

    @Mock private ITeamRepository teamRepository;
    @Mock private ICategoryRepository categoryRepository;
    @Mock private TeamMapper teamMapper;
    @Mock private JoinCodeGenerator joinCodeGenerator;
    @Mock private TeamAdministratorChecker teamAdministratorChecker;
    @Mock private com.platform.backend.modules.billing.application.iservices.IPlanLimitsService planLimitsService;
    @Mock private com.platform.backend.modules.billing.application.iservices.IPlanOverageService planOverageService;

    private TeamsService teamsService;
    private TeamsEntity team;

    @BeforeEach
    void setUp() {
        // The access rule runs for real: whether the caller administers the team is the only thing the checker answers.
        teamsService = new TeamsService(teamRepository, categoryRepository, teamMapper, joinCodeGenerator,
                new TeamManagementAccess(teamAdministratorChecker), planLimitsService, planOverageService);
        team = new TeamsEntity();
        team.setId(UUID.randomUUID());
        team.setName("Tigres");
        lenient().when(teamRepository.findActiveById(team.getId())).thenReturn(Optional.of(team));
    }

    @AfterEach
    void clearSecurityContext() {
        TenantTestSupport.actAsNobody();
    }

    // ─── generateJoinCode ───────────────────────────────────────────────────────

    @Test
    void generateJoinCode_whenTheTeamHasNone_thenItGetsTheDrawnCode() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        when(joinCodeGenerator.generate()).thenReturn("AB3D9FK2");
        when(teamRepository.existsActiveByJoinCode("AB3D9FK2")).thenReturn(false);
        when(teamRepository.save(team)).thenReturn(team);

        TeamJoinCodeResponse response = teamsService.generateJoinCode(team.getId());

        assertThat(response.getTeamId()).isEqualTo(team.getId());
        assertThat(response.getJoinCode()).isEqualTo("AB3D9FK2");
        assertThat(team.getJoinCode()).isEqualTo("AB3D9FK2");
    }

    @Test
    void generateJoinCode_whenTheTeamHadACode_thenTheOldOneIsReplaced() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        team.setJoinCode("OLDCODE1");
        when(joinCodeGenerator.generate()).thenReturn("NEWCODE2");
        when(teamRepository.save(team)).thenReturn(team);

        teamsService.generateJoinCode(team.getId());

        assertThat(team.getJoinCode()).isEqualTo("NEWCODE2");
    }

    @Test
    void generateJoinCode_whenTheDrawnCodeIsAlreadyTaken_thenAnotherIsDrawn() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        when(joinCodeGenerator.generate()).thenReturn("TAKEN001", "FREE0002");
        when(teamRepository.existsActiveByJoinCode("TAKEN001")).thenReturn(true);
        when(teamRepository.existsActiveByJoinCode("FREE0002")).thenReturn(false);
        when(teamRepository.save(team)).thenReturn(team);

        teamsService.generateJoinCode(team.getId());

        assertThat(team.getJoinCode()).isEqualTo("FREE0002");
    }

    @Test
    void generateJoinCode_whenEveryDrawnCodeIsTaken_thenItGivesUpWithoutChangingTheTeam() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        when(joinCodeGenerator.generate()).thenReturn("TAKEN001");
        when(teamRepository.existsActiveByJoinCode("TAKEN001")).thenReturn(true);

        assertThatThrownBy(() -> teamsService.generateJoinCode(team.getId()))
                .isInstanceOf(IllegalStateException.class);

        verify(joinCodeGenerator, times(5)).generate();
        verify(teamRepository, never()).save(any());
        assertThat(team.getJoinCode()).isNull();
    }

    // ─── disableJoinCode and getJoinCode ────────────────────────────────────────

    @Test
    void disableJoinCode_whenTheTeamHadACode_thenNobodyCanJoinWithItAnyMore() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        team.setJoinCode("AB3D9FK2");
        when(teamRepository.save(team)).thenReturn(team);

        TeamJoinCodeResponse response = teamsService.disableJoinCode(team.getId());

        assertThat(response.getJoinCode()).isNull();
        assertThat(team.getJoinCode()).isNull();
    }

    @Test
    void getJoinCode_whenTheCallerMayChangeTheTeam_thenItIsRead() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        team.setJoinCode("AB3D9FK2");

        assertThat(teamsService.getJoinCode(team.getId()).getJoinCode()).isEqualTo("AB3D9FK2");
    }

    @Test
    void getJoinCode_whenTheTeamAdmitsNoCodes_thenTheAnswerHasNoCode() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());

        assertThat(teamsService.getJoinCode(team.getId()).getJoinCode()).isNull();
    }

    @Test
    void getJoinCode_whenTheCallerIsAnotherPlayerWhoDidNotCreateTheTeam_thenItIsForbidden() {
        TenantTestSupport.actAsMobileAccount(UUID.randomUUID(), "juan@email.com");

        assertThatThrownBy(() -> teamsService.getJoinCode(team.getId()))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage(AccessError.NOT_THE_CREATOR.name());
    }

    @Test
    void generateJoinCode_whenTheCallerIsAnotherPlayerWhoDidNotCreateTheTeam_thenNoCodeIsDrawn() {
        TenantTestSupport.actAsMobileAccount(UUID.randomUUID(), "juan@email.com");

        assertThatThrownBy(() -> teamsService.generateJoinCode(team.getId()))
                .isInstanceOf(AccessDeniedException.class);

        verify(joinCodeGenerator, never()).generate();
    }

    // ─── the administrators of the team ─────────────────────────────────────────

    @Test
    void getJoinCode_whenTheCallerAdministersTheTeam_thenItIsRead() {
        UUID callerId = UUID.randomUUID();
        TenantTestSupport.actAsMobileAccount(callerId, "luis@email.com");
        when(teamAdministratorChecker.isTeamAdministrator(team.getId(), "luis@email.com")).thenReturn(true);
        team.setJoinCode("AB3D9FK2");

        assertThat(teamsService.getJoinCode(team.getId()).getJoinCode()).isEqualTo("AB3D9FK2");
    }

    @Test
    void generateJoinCode_whenTheCallerAdministersTheTeam_thenTheCodeIsReplaced() {
        TenantTestSupport.actAsMobileAccount(UUID.randomUUID(), "luis@email.com");
        when(teamAdministratorChecker.isTeamAdministrator(team.getId(), "luis@email.com")).thenReturn(true);
        when(joinCodeGenerator.generate()).thenReturn("NEWCODE2");
        when(teamRepository.save(team)).thenReturn(team);

        teamsService.generateJoinCode(team.getId());

        assertThat(team.getJoinCode()).isEqualTo("NEWCODE2");
    }

    @Test
    void disableJoinCode_whenTheCallerAdministersTheTeam_thenTheCodeIsSwitchedOff() {
        TenantTestSupport.actAsMobileAccount(UUID.randomUUID(), "luis@email.com");
        when(teamAdministratorChecker.isTeamAdministrator(team.getId(), "luis@email.com")).thenReturn(true);
        team.setJoinCode("AB3D9FK2");
        when(teamRepository.save(team)).thenReturn(team);

        assertThat(teamsService.disableJoinCode(team.getId()).getJoinCode()).isNull();
    }

    @Test
    void getJoinCode_whenTheCallerOnlyAdministersAnotherTeam_thenItIsForbidden() {
        TenantTestSupport.actAsMobileAccount(UUID.randomUUID(), "luis@email.com");
        // The checker answers per team: luis administers some other team, not this one.
        when(teamAdministratorChecker.isTeamAdministrator(team.getId(), "luis@email.com")).thenReturn(false);

        assertThatThrownBy(() -> teamsService.getJoinCode(team.getId()))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage(AccessError.NOT_THE_CREATOR.name());
    }

    @Test
    void getJoinCode_whenTheCallerCreatedTheTeam_thenTheyNeedNoAdministration() {
        UUID creatorId = UUID.randomUUID();
        TenantTestSupport.actAsMobileAccount(creatorId, "creador@email.com");
        team.setCreatedBy(creatorId);
        team.setJoinCode("AB3D9FK2");

        assertThat(teamsService.getJoinCode(team.getId()).getJoinCode()).isEqualTo("AB3D9FK2");
        verify(teamAdministratorChecker, never()).isTeamAdministrator(any(), any());
    }

    // ─── an inactive team ───────────────────────────────────────────────────────

    @Test
    void generateJoinCode_whenTheTeamIsInactive_thenNoCodeIsDrawn() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        team.setStatus(TeamStatus.INACTIVE.name());

        assertThatThrownBy(() -> teamsService.generateJoinCode(team.getId()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(TeamError.TEAM_INACTIVE.name());

        verify(joinCodeGenerator, never()).generate();
        verify(teamRepository, never()).save(any());
    }

    @Test
    void disableJoinCode_whenTheTeamIsInactive_thenTheCodeCanStillBeSwitchedOff() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        team.setStatus(TeamStatus.INACTIVE.name());
        team.setJoinCode("AB3D9FK2");
        when(teamRepository.save(team)).thenReturn(team);

        assertThat(teamsService.disableJoinCode(team.getId()).getJoinCode()).isNull();
    }

    @Test
    void generateJoinCode_whenTheTeamDoesNotExist_thenItIsNotFound() {
        TenantTestSupport.actAsOrganizationAdmin(UUID.randomUUID());
        UUID unknownId = UUID.randomUUID();
        when(teamRepository.findActiveById(unknownId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> teamsService.generateJoinCode(unknownId))
                .isInstanceOf(EntityNotFoundException.class);
    }
}
