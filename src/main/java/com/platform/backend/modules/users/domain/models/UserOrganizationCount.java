package com.platform.backend.modules.users.domain.models;

import java.util.UUID;

/**
 * How many accounts a list has in one organization.
 *
 * @param organizationId the organization; null for the accounts that belong to none, that is, to the platform owner
 */
public record UserOrganizationCount(UUID organizationId, long accounts) {}
