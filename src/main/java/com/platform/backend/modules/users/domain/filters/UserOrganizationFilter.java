package com.platform.backend.modules.users.domain.filters;

import java.util.UUID;

/**
 * Which organization's accounts a list is narrowed to. It only matters to whoever sees every organization (the platform
 * owner): for an administrator of an organization the tenant filter already leaves just their own accounts.
 *
 * @param organizationId      only the accounts of this organization; null means no such condition
 * @param withoutOrganization only the accounts that belong to no organization, that is, to the platform owner
 */
public record UserOrganizationFilter(UUID organizationId, boolean withoutOrganization) {

    /** No narrowing: the accounts of every organization the caller sees. */
    public static final UserOrganizationFilter ANY = new UserOrganizationFilter(null, false);

    /** The accounts that belong to no organization. */
    public static final UserOrganizationFilter PLATFORM = new UserOrganizationFilter(null, true);

    public static UserOrganizationFilter of(UUID organizationId) {
        return new UserOrganizationFilter(organizationId, false);
    }
}
