package com.platform.backend.modules.players.application.services;

import com.platform.backend.modules.players.domain.entities.PlayersEntity;
import com.platform.backend.modules.players.domain.entities.TeamMembersEntity;
import com.platform.backend.modules.players.domain.exception.PlayerError;
import com.platform.backend.modules.players.domain.irepositories.IPlayerRepository;
import com.platform.backend.modules.players.domain.irepositories.ITeamMemberRepository;
import com.platform.backend.modules.users.application.iservices.IAccountCapabilitiesService;
import com.platform.backend.modules.users.domain.enums.AccountCapability;
import com.platform.backend.shared.infraestructure.tenancy.TenantTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The roster of a team is the organizer's, and also the team manager's, but only of the team they play for. */
@ExtendWith(MockitoExtension.class)
class TeamRosterAccessTest {

    private static final UUID CALLER_ID = UUID.randomUUID();
    private static final String CALLER_EMAIL = "dirigente@email.com";

    @Mock private IAccountCapabilitiesService accountCapabilities;
    @Mock private IPlayerRepository playerRepository;
    @Mock private ITeamMemberRepository teamMemberRepository;

    @InjectMocks
    private TeamRosterAccess access;

    private UUID teamId;
    private UUID otherTeamId;
    private PlayersEntity callerPlayer;

    @BeforeEach
    void setUp() {
        teamId = UUID.randomUUID();
        otherTeamId = UUID.randomUUID();
        callerPlayer = new PlayersEntity();
        callerPlayer.setId(UUID.randomUUID());
        callerPlayer.setEmail(CALLER_EMAIL);
        lenient().when(playerRepository.findByEmail(CALLER_EMAIL)).thenReturn(Optional.of(callerPlayer));
        lenient().when(teamMemberRepository.findActiveByPlayerIdAndTeamId(any(), any())).thenReturn(Optional.empty());
        lenient().when(teamMemberRepository.findActiveByPlayerIdAndTeamId(callerPlayer.getId(), teamId))
                .thenReturn(Optional.of(mock(TeamMembersEntity.class)));
    }

    @AfterEach
    void clearSecurityContext() {
        TenantTestSupport.actAsNobody();
    }

    private void actAsAccountOfTheApp(boolean isTeamManager) {
        TenantTestSupport.actAsMobileAccount(CALLER_ID, CALLER_EMAIL);
        lenient().when(accountCapabilities.has(CALLER_ID, AccountCapability.MANAGE_TEAM_ROSTER)).thenReturn(isTeamManager);
    }

    @Test
    void anAdministratorMayManageAnyTeamWithoutLookingAnythingUp() {
        TenantTestSupport.actAsOrganizationAdmin(CALLER_ID, UUID.randomUUID());

        assertThat(access.callerMayManage(otherTeamId)).isTrue();
        assertThatCode(() -> access.requireCallerMayManage(otherTeamId)).doesNotThrowAnyException();
        verifyNoInteractions(accountCapabilities, playerRepository, teamMemberRepository);
    }

    @Test
    void aTeamManagerMayManageTheTeamTheyPlayFor() {
        actAsAccountOfTheApp(true);

        assertThat(access.callerMayManage(teamId)).isTrue();
        assertThatCode(() -> access.requireCallerMayManage(teamId)).doesNotThrowAnyException();
    }

    @Test
    void aTeamManagerMayNotManageAnotherTeam() {
        actAsAccountOfTheApp(true);

        assertThat(access.callerMayManage(otherTeamId)).isFalse();
        assertThatThrownBy(() -> access.requireCallerMayManage(otherTeamId))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage(PlayerError.NOT_ALLOWED_FOR_TEAM.name());
    }

    @Test
    void anAccountWithoutTheCapabilityMayNotManageEvenTheTeamTheyPlayFor() {
        actAsAccountOfTheApp(false);

        assertThat(access.callerMayManage(teamId)).isFalse();
        assertThatThrownBy(() -> access.requireCallerMayManage(teamId))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage(PlayerError.NOT_ALLOWED_FOR_TEAM.name());
    }

    @Test
    void aTeamManagerWhoseAccountHasNoPlayerMayManageNothing() {
        actAsAccountOfTheApp(true);
        when(playerRepository.findByEmail(CALLER_EMAIL)).thenReturn(Optional.empty());

        assertThat(access.callerMayManage(teamId)).isFalse();
    }

    @Test
    void aTeamManagerWhosePlayerWasDeletedMayManageNothing() {
        actAsAccountOfTheApp(true);
        callerPlayer.setDeletedAt(java.time.LocalDateTime.now());

        assertThat(access.callerMayManage(teamId)).isFalse();
    }

    @Test
    void callerIsTeamManager_saysWhetherTheCapabilityIsHeldWithoutLookingAtTeams() {
        actAsAccountOfTheApp(true);

        assertThat(access.callerIsTeamManager()).isTrue();
        verifyNoInteractions(playerRepository, teamMemberRepository);
    }
}
