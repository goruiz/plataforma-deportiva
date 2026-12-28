package com.platform.backend.modules.teams.application.services;

import com.platform.backend.modules.billing.application.iservices.IPlanLimitsService;
import com.platform.backend.modules.billing.application.iservices.IPlanOverageService;
import com.platform.backend.modules.events.domain.irepositories.ICategoryRepository;
import com.platform.backend.modules.teams.application.iservices.ITeamsService;
import com.platform.backend.modules.teams.application.mappers.TeamMapper;
import com.platform.backend.modules.teams.domain.entities.TeamsEntity;
import com.platform.backend.modules.teams.domain.enums.TeamStatus;
import com.platform.backend.modules.teams.domain.exception.TeamError;
import com.platform.backend.modules.teams.domain.irepositories.ITeamRepository;
import com.platform.backend.modules.teams.presentation.requests.CreateTeamRequest.CreateTeamRequest;
import com.platform.backend.modules.teams.presentation.requests.UpdateTeamRequest.UpdateTeamRequest;
import com.platform.backend.modules.teams.presentation.responses.TeamJoinCodeResponse.TeamJoinCodeResponse;
import com.platform.backend.modules.teams.presentation.responses.TeamResponse.TeamResponse;
import com.platform.backend.shared.domain.tenancy.TenantScope;
import com.platform.backend.shared.domain.utils.SoftDeleteHelper;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import com.platform.backend.shared.infraestructure.security.CreatorAccess;
import com.platform.backend.shared.infraestructure.tenancy.CurrentTenant;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TeamsService implements ITeamsService {

    private static final String NAME_FIELD = "name";
    private static final String CATEGORY_FIELD = "categoryId";
    private static final String STATUS_FIELD = "status";

    /** A code that collides with an existing one is drawn again; with 32^8 codes a second attempt is already unlikely. */
    private static final int MAX_JOIN_CODE_ATTEMPTS = 5;

    private final ITeamRepository teamRepository;
    private final ICategoryRepository categoryRepository;
    private final TeamMapper teamMapper;
    private final JoinCodeGenerator joinCodeGenerator;
    private final TeamManagementAccess teamManagementAccess;
    private final IPlanLimitsService planLimitsService;
    private final IPlanOverageService planOverageService;

    @Transactional(readOnly = true)
    @Override
    public List<TeamResponse> getAll() {
        List<TeamResponse> responses = teamRepository.findAllActive()
                .stream()
                .map(teamMapper::toResponse)
                .toList();
        flagLockedByPlan(responses);
        return responses;
    }

    /** One lookup per organization, not per team. */
    private void flagLockedByPlan(List<TeamResponse> responses) {
        Set<UUID> locked = planOverageService.lockedTeamIdsOf(
                responses.stream().map(TeamResponse::getOrganizationId).toList());
        responses.forEach(response -> response.setLockedByPlan(locked.contains(response.getId())));
    }

    @Transactional(readOnly = true)
    @Override
    public TeamResponse getById(UUID id) {
        return teamMapper.toResponse(findActiveOrThrow(id));
    }

    @Transactional
    @Override
    public TeamResponse create(CreateTeamRequest request) {
        String name = request.getName().trim();
        if (teamRepository.existsByName(name)) {
            throw nameAlreadyExists();
        }
        validateCategoryExists(request.getCategoryId());
        requireRoomInPlan();

        TeamsEntity team = teamMapper.toEntity(request);
        team.setName(name);
        team.setLogoUrl(blankToNull(request.getLogoUrl()));
        return teamMapper.toResponse(teamRepository.save(team));
    }

    @Transactional
    @Override
    public TeamResponse update(UUID id, UpdateTeamRequest request) {
        TeamsEntity team = findActiveOrThrow(id);
        CreatorAccess.requireAdminOrCreator(team.getCreatedBy());
        validateNameIsFree(request, id);
        validateCategoryExists(request.getCategoryId());
        validateStatus(request.getStatus());
        requireRoomWhenReactivating(team, request.getStatus());

        teamMapper.updateEntity(team, request);
        if (request.getLogoUrl() != null) {
            team.setLogoUrl(blankToNull(request.getLogoUrl()));
        }
        return teamMapper.toResponse(teamRepository.save(team));
    }

    @Transactional
    @Override
    public void delete(UUID id) {
        TeamsEntity team = findActiveOrThrow(id);
        CreatorAccess.requireAdminOrCreator(team.getCreatedBy());
        SoftDeleteHelper.prepareForDeletion(team);
        teamRepository.delete(team);
    }

    @Transactional
    @Override
    public void hardDelete(UUID id) {
        TeamsEntity team = teamRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Team not found with id: " + id));
        CreatorAccess.requireAdminOrCreator(team.getCreatedBy());
        teamRepository.hardDelete(team);
    }

    @Transactional(readOnly = true)
    @Override
    public TeamJoinCodeResponse getJoinCode(UUID id) {
        return toJoinCodeResponse(findTeamOfCreatorOrAdmin(id));
    }

    @Transactional
    @Override
    public TeamJoinCodeResponse generateJoinCode(UUID id) {
        TeamsEntity team = findTeamOfCreatorOrAdmin(id);
        team.requireActive();
        team.setJoinCode(drawUnusedJoinCode());
        return toJoinCodeResponse(teamRepository.save(team));
    }

    @Transactional
    @Override
    public TeamJoinCodeResponse disableJoinCode(UUID id) {
        TeamsEntity team = findTeamOfCreatorOrAdmin(id);
        team.setJoinCode(null);
        return toJoinCodeResponse(teamRepository.save(team));
    }

    /**
     * Whoever holds the code can bring anyone into the team, so only who manages the team may read or change it: an
     * administrator, whoever created it, and the administrators the team has named.
     */
    private TeamsEntity findTeamOfCreatorOrAdmin(UUID id) {
        TeamsEntity team = findActiveOrThrow(id);
        teamManagementAccess.requireCanManage(team);
        return team;
    }

    private String drawUnusedJoinCode() {
        for (int attempt = 0; attempt < MAX_JOIN_CODE_ATTEMPTS; attempt++) {
            String code = joinCodeGenerator.generate();
            if (!teamRepository.existsActiveByJoinCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not draw an unused join code");
    }

    private TeamJoinCodeResponse toJoinCodeResponse(TeamsEntity team) {
        return new TeamJoinCodeResponse(team.getId(), team.getJoinCode());
    }

    private TeamsEntity findActiveOrThrow(UUID id) {
        return teamRepository.findActiveById(id)
                .orElseThrow(() -> new EntityNotFoundException("Team not found with id: " + id));
    }

    /** The name is optional in an update; when sent it is trimmed in place so the mapper copies the clean value. */
    private void validateNameIsFree(UpdateTeamRequest request, UUID teamId) {
        if (request.getName() == null) {
            return;
        }
        String name = request.getName().trim();
        if (teamRepository.existsByNameExcludingId(name, teamId)) {
            throw nameAlreadyExists();
        }
        request.setName(name);
    }

    // The relation is a plain UUID column (no foreign key), so the existence check lives here.
    private void validateCategoryExists(UUID categoryId) {
        if (categoryId != null && categoryRepository.findActiveById(categoryId).isEmpty()) {
            throw new FieldValidationException(CATEGORY_FIELD, TeamError.CATEGORY_NOT_FOUND.name());
        }
    }

    private void validateStatus(String status) {
        if (status != null && !TeamStatus.isValid(status)) {
            throw new FieldValidationException(STATUS_FIELD, TeamError.INVALID_STATUS.name());
        }
    }

    /** A switched off team does not count, so switching one on again needs the same room as creating it. */
    private void requireRoomWhenReactivating(TeamsEntity team, String requestedStatus) {
        if (team.isInactive() && TeamStatus.ACTIVE.name().equals(requestedStatus)) {
            requireRoomInPlan();
        }
    }

    /** Whoever has no organization (the platform owner) is never limited. */
    private void requireRoomInPlan() {
        TenantScope scope = CurrentTenant.scope();
        UUID organizationId = scope.restricted() ? scope.organizationId() : null;
        if (organizationId != null) {
            planLimitsService.requireCanCreateTeam(organizationId,
                    () -> teamRepository.countActiveByOrganizationId(organizationId));
        }
    }

    private FieldValidationException nameAlreadyExists() {
        return new FieldValidationException(NAME_FIELD, TeamError.NAME_ALREADY_EXISTS.name());
    }

    /** A blank logo means "no logo": clients never have to deal with an empty string. */
    private String blankToNull(String text) {
        return StringUtils.hasText(text) ? text.trim() : null;
    }
}
