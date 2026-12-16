package com.platform.backend.modules.users.domain.irepositories;

import com.platform.backend.modules.users.domain.entities.UsersEntity;
import com.platform.backend.modules.users.domain.filters.UserListFilter;
import com.platform.backend.modules.users.domain.models.UserOrganizationCount;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.domain.pagination.PageResult;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IUserRepository {

    UsersEntity save(UsersEntity user);

    /** One page of the active accounts that match the filter, ordered by name, then email. */
    PageResult<UsersEntity> findActivePage(UserListFilter filter, PageQuery pageQuery);

    /** How many active accounts match the filter. */
    long countActive(UserListFilter filter);

    /** How many active accounts match the filter in each organization (the accounts of no organization are one more line). */
    List<UserOrganizationCount> countActiveByOrganization(UserListFilter filter);

    /** How many active accounts of the organization hold the role (the plan limits its administrators). */
    long countActiveWithRoleInOrganization(UUID organizationId, UUID roleId);

    Optional<UsersEntity> findById(UUID id);

    /**
     * The account that can still be used with that email. An erased account keeps its row (its history stays under
     * the erased name) but is never found here: it cannot sign in, reset its password nor be looked up again.
     */
    Optional<UsersEntity> findActiveByEmail(String email);

    /** Usernames are unique in the whole platform, so this looks at every organization, not only the caller's. */
    Optional<UsersEntity> findByUsername(String username);

    /** Emails are unique in the whole platform, so this looks at every organization, not only the caller's. */
    boolean existsByEmail(String email);

    boolean existsActiveByOrganizationId(UUID organizationId);

    /**
     * Whether the account still has a valid session for a token issued at that moment: it exists, is not deleted or
     * suspended and has not signed out since. Scalar on purpose: it never loads the entity.
     */
    boolean hasSessionValidAt(UUID id, LocalDateTime issuedAt);

    /**
     * Closes the open sessions of every active account of the organization: a token issued before {@code at} stops
     * working. Answers how many accounts were reached. One statement, not a load of the accounts.
     */
    int closeSessionsOfOrganization(UUID organizationId, LocalDateTime at);

    /** Whether the active account with that email has confirmed it. Scalar for the same reason. */
    boolean hasVerifiedEmail(String email);

    Optional<UsersEntity> findActiveById(UUID id);

    /**
     * Puts the account with that email in an organization, whatever organization the caller sees; an account that holds
     * one of {@code privilegedRoleIds} is left alone. Returns how many accounts changed.
     */
    int assignOrganizationToPlayerAccount(String email, UUID organizationId, Collection<UUID> privilegedRoleIds);

    /** Takes the account with that email out of its organization; same exceptions as above. */
    int clearOrganizationOfPlayerAccount(String email, Collection<UUID> privilegedRoleIds);

    void hardDelete(UsersEntity user);
}
