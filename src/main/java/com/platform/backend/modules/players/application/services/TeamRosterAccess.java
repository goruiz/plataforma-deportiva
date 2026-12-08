package com.platform.backend.modules.players.application.services;

import com.platform.backend.modules.players.domain.exception.PlayerError;
import com.platform.backend.modules.players.domain.irepositories.IPlayerRepository;
import com.platform.backend.modules.players.domain.irepositories.ITeamMemberRepository;
import com.platform.backend.modules.users.application.iservices.IAccountCapabilitiesService;
import com.platform.backend.modules.users.domain.enums.AccountCapability;
import com.platform.backend.shared.infraestructure.security.CurrentCaller;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Who may change the roster of a team: an administrator, or a "dirigente de equipo" (the account capability
 * {@link AccountCapability#MANAGE_TEAM_ROSTER}) who plays for that very team. Having the role is not enough: a team
 * manager only ever works on their own team.
 */
@Component
@RequiredArgsConstructor
public class TeamRosterAccess {

    private final IAccountCapabilitiesService accountCapabilities;
    private final IPlayerRepository playerRepository;
    private final ITeamMemberRepository teamMemberRepository;

    /** Whether the caller holds the capability at all, before looking at which team: a cheap way to rule most callers out. */
    public boolean callerIsTeamManager() {
        return accountCapabilities.has(CurrentCaller.require().getId(), AccountCapability.MANAGE_TEAM_ROSTER);
    }

    public boolean callerMayManage(UUID teamId) {
        return CurrentCaller.isAdministrator() || (callerIsTeamManager() && callerPlaysFor(teamId));
    }

    public void requireCallerMayManage(UUID teamId) {
        if (!callerMayManage(teamId)) {
            throw new AccessDeniedException(PlayerError.NOT_ALLOWED_FOR_TEAM.name());
        }
    }

    private boolean callerPlaysFor(UUID teamId) {
        return playerRepository.findByEmail(CurrentCaller.require().getEmail())
                .filter(player -> player.getDeletedAt() == null)
                .flatMap(player -> teamMemberRepository.findActiveByPlayerIdAndTeamId(player.getId(), teamId))
                .isPresent();
    }
}
