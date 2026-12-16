package com.platform.backend.modules.users.presentation.responses.UserOrganizationCountResponse;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** How many accounts of a tab belong to one organization; the line without an organization is the platform owner's own. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserOrganizationCountResponse {
    /** Null for the accounts that belong to no organization. */
    private UUID organizationId;
    private long accounts;
}
