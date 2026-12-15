package com.platform.backend.modules.billing.domain.irepositories;

import com.platform.backend.modules.billing.domain.entities.OrganizationSubscriptionEntity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ISubscriptionRepository {

    OrganizationSubscriptionEntity save(OrganizationSubscriptionEntity subscription);

    Optional<OrganizationSubscriptionEntity> findByOrganizationId(UUID organizationId);

    /** Same as {@link #findByOrganizationId} but locks the row until the transaction ends, so two payments cannot both extend it. */
    Optional<OrganizationSubscriptionEntity> lockByOrganizationId(UUID organizationId);

    List<OrganizationSubscriptionEntity> findAll();
}
