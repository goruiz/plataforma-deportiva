package com.platform.backend.modules.players.application.services;

import com.platform.backend.modules.events.domain.exception.CategoryEligibilityError;
import com.platform.backend.modules.events.domain.irepositories.ICategoryRepository;
import com.platform.backend.modules.events.domain.models.CategoryRequirements;
import com.platform.backend.modules.players.application.mappers.PlayerMapper;
import com.platform.backend.modules.players.domain.entities.PlayersEntity;
import com.platform.backend.modules.players.domain.entities.TeamInvitationsEntity;
import com.platform.backend.modules.players.domain.enums.InvitationType;
import com.platform.backend.modules.players.domain.exception.PlayerError;
import com.platform.backend.modules.players.domain.irepositories.IPlayerRepository;
import com.platform.backend.modules.players.domain.irepositories.ITeamInvitationRepository;
import com.platform.backend.modules.players.presentation.requests.InviteRegisterRequest.InviteRegisterRequest;
import com.platform.backend.modules.teams.domain.entities.TeamsEntity;
import com.platform.backend.modules.teams.domain.irepositories.ITeamRepository;
import com.platform.backend.modules.users.application.iservices.IPlayerAccountOrganizationService;
import com.platform.backend.shared.domain.exception.AccessError;
import com.platform.backend.shared.infraestructure.email.EmailService;
import com.platform.backend.shared.infraestructure.tenancy.TenantTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * What a "dirigente de equipo" does for their team: invite people to it and take players out of it. Whether the caller
 * really is the manager of THAT team is {@link TeamRosterAccess}'s business (see its own test); here it is a collaborator
 * that either lets them in or refuses.
 */
@ExtendWith(MockitoExtension.class)
class PlayersServiceTeamManagerTest {

    private static final String INVITED_EMAIL = "ana@email.com";
    private static final UUID MANAGER_ID = UUID.randomUUID();
    private static final String MANAGER_EMAIL = "dirigente@email.com";

    @Mock private IPlayerRepository playerRepository;
    @Mock private ITeamRepository teamRepository;
    @Mock private ITeamInvitationRepository teamInvitationRepository;
    @Mock private EmailService emailService;
    @Mock private IPlayerAccountOrganizationService playerAccountOrganizationService;
    @Mock private TeamRosterAccess teamRosterAccess;
    @Mock private ICategoryRepository categoryRepository;
    @Spy private PlayerMapper playerMapper = Mappers.getMapper(PlayerMapper.class);

    @InjectMocks
    private PlayersService playersService;

    private InMemoryTeamMembers memberships;
    private TeamsEntity team;
    private PlayersEntity registeredPlayer;

    @BeforeEach
    void setUp() {
        memberships = new InMemoryTeamMembers();
        PlayersServiceTestSupport.useInMemoryMemberships(playersService, playerMapper, memberships, playerAccountOrganizationService);
        team = PlayersServiceTestSupport.team("Los Tigres", UUID.randomUUID());
        registeredPlayer = PlayersServiceTestSupport.player(INVITED_EMAIL);
        registeredPlayer.setFirstName("Ana");
        registeredPlayer.setLastName("Gómez");
        lenient().when(teamRepository.findActiveById(team.getId())).thenReturn(Optional.of(team));
        lenient().when(playerRepository.findActiveById(registeredPlayer.getId())).thenReturn(Optional.of(registeredPlayer));
    }

    @AfterEach
    void clearSecurityContext() {
        TenantTestSupport.actAsNobody();
    }

    private void actAsTeamManager() {
        TenantTestSupport.actAsMobileAccount(MANAGER_ID, MANAGER_EMAIL);
        lenient().when(teamRosterAccess.callerIsTeamManager()).thenReturn(true);
    }

    private void refuseTheCallerForThisTeam() {
        doThrow(new AccessDeniedException(PlayerError.NOT_ALLOWED_FOR_TEAM.name()))
                .when(teamRosterAccess).requireCallerMayManage(team.getId());
    }

    private InviteRegisterRequest invitation(String email) {
        InviteRegisterRequest request = new InviteRegisterRequest();
        request.setEmail(email);
        request.setTeamId(team.getId());
        return request;
    }

    /** The team's category asks for women, as an example of a rule that excludes some people for good. */
    private void teamCategoryAdmitsOnlyWomen() {
        UUID categoryId = UUID.randomUUID();
        team.setCategoryId(categoryId);
        when(categoryRepository.findRequirementsByIds(anyCollection()))
                .thenReturn(Map.of(categoryId, new CategoryRequirements("FEMALE", null, null)));
        PlayersServiceTestSupport.useRealEligibilityAndPersonalData(playersService, new PlayerEligibilityPolicy(categoryRepository));
    }

    // ─── inviteRegister ─────────────────────────────────────────────────────────

    @Test
    void inviteRegister_whenTheCallerManagesTheTeam_thenTheInvitationIsSent() {
        actAsTeamManager();
        when(playerRepository.findAnyActiveByEmail(INVITED_EMAIL)).thenReturn(Optional.empty());

        playersService.inviteRegister(invitation("Ana@Email.com"));

        verify(teamRosterAccess).requireCallerMayManage(team.getId());
        ArgumentCaptor<TeamInvitationsEntity> saved = ArgumentCaptor.forClass(TeamInvitationsEntity.class);
        verify(teamInvitationRepository).save(saved.capture());
        assertThat(saved.getValue().getType()).isEqualTo(InvitationType.NEW_USER.name());
        verify(emailService).sendRegistrationInvitation(INVITED_EMAIL, "Los Tigres", saved.getValue().getToken());
    }

    @Test
    void inviteRegister_whenTheCallerDoesNotManageTheTeam_thenNothingIsReadSavedNorEmailed() {
        actAsTeamManager();
        refuseTheCallerForThisTeam();

        assertThatThrownBy(() -> playersService.inviteRegister(invitation(INVITED_EMAIL)))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage(PlayerError.NOT_ALLOWED_FOR_TEAM.name());

        // Not even whether the team exists or whether the person is registered: a stranger learns nothing.
        verifyNoInteractions(teamRepository, playerRepository, teamInvitationRepository, emailService);
    }

    @Test
    void inviteRegister_whenATeamManagerInvitesSomeoneTheCategoryExcludes_thenOnlyTheyCannotBeInvitedIsSaid() {
        actAsTeamManager();
        teamCategoryAdmitsOnlyWomen();
        registeredPlayer.setGender("MALE");
        when(playerRepository.findAnyActiveByEmail(INVITED_EMAIL)).thenReturn(Optional.of(registeredPlayer));

        assertThatThrownBy(() -> playersService.inviteRegister(invitation(INVITED_EMAIL)))
                .isInstanceOf(IllegalStateException.class)
                // Not CATEGORY_GENDER_NOT_ALLOWED: the gender of a registered person is not for a team manager to find out.
                .hasMessage(PlayerError.CANNOT_INVITE.name());

        verify(teamInvitationRepository, never()).save(any());
        verify(emailService, never()).sendTeamInvitation(anyString(), anyString(), anyString());
    }

    @Test
    void inviteRegister_whenAnAdministratorInvitesSomeoneTheCategoryExcludes_thenTheyAreToldWhy() {
        TenantTestSupport.actAsOrganizationAdmin(MANAGER_ID, UUID.randomUUID());
        teamCategoryAdmitsOnlyWomen();
        registeredPlayer.setGender("MALE");
        when(playerRepository.findAnyActiveByEmail(INVITED_EMAIL)).thenReturn(Optional.of(registeredPlayer));

        assertThatThrownBy(() -> playersService.inviteRegister(invitation(INVITED_EMAIL)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(CategoryEligibilityError.CATEGORY_GENDER_NOT_ALLOWED.name());
    }

    @Test
    void inviteRegister_whenARegisteredPersonHasNotSaidTheirGenderYet_thenATeamManagerCanStillInviteThem() {
        actAsTeamManager();
        teamCategoryAdmitsOnlyWomen();
        when(playerRepository.findAnyActiveByEmail(INVITED_EMAIL)).thenReturn(Optional.of(registeredPlayer));

        playersService.inviteRegister(invitation(INVITED_EMAIL));

        verify(teamInvitationRepository).save(any());
        verify(emailService).sendTeamInvitation(INVITED_EMAIL, "Ana Gómez", "Los Tigres");
    }

    // ─── removeFromTeam ─────────────────────────────────────────────────────────

    @Test
    void removeFromTeam_whenATeamManagerTakesATeammateOut_thenTheyAreOut() {
        actAsTeamManager();
        memberships.put(registeredPlayer, team);

        playersService.removeFromTeam(registeredPlayer.getId(), team.getId());

        verify(teamRosterAccess).requireCallerMayManage(team.getId());
        assertThat(memberships.activeTeamsOf(registeredPlayer)).isEmpty();
    }

    @Test
    void removeFromTeam_whenTheCallerManagesAnotherTeam_thenTheyAreRefusedAndThePlayerStays() {
        actAsTeamManager();
        refuseTheCallerForThisTeam();
        memberships.put(registeredPlayer, team);

        assertThatThrownBy(() -> playersService.removeFromTeam(registeredPlayer.getId(), team.getId()))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage(PlayerError.NOT_ALLOWED_FOR_TEAM.name());

        assertThat(memberships.activeTeamsOf(registeredPlayer)).containsExactly(team);
    }

    @Test
    void removeFromTeam_whenTheCallerIsNotATeamManager_thenItIsStillRefusedAsNotYourself() {
        TenantTestSupport.actAsMobileAccount(MANAGER_ID, MANAGER_EMAIL);
        memberships.put(registeredPlayer, team);

        assertThatThrownBy(() -> playersService.removeFromTeam(registeredPlayer.getId(), team.getId()))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessage(AccessError.NOT_YOURSELF.name());

        verify(teamRosterAccess, never()).requireCallerMayManage(team.getId());
        assertThat(memberships.activeTeamsOf(registeredPlayer)).containsExactly(team);
    }
}
