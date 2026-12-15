package com.platform.backend.modules.billing.infrastructure.persistence.repositories;

import com.platform.backend.modules.billing.domain.entities.OrganizationSubscriptionEntity;
import com.platform.backend.modules.billing.domain.irepositories.ISubscriptionRepository;
import com.platform.backend.modules.billing.infrastructure.persistence.jpa.SubscriptionsJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class SubscriptionRepository implements ISubscriptionRepository {

    private final SubscriptionsJpaRepository jpaRepository;

    @Override
    public OrganizationSubscriptionEntity save(OrganizationSubscriptionEntity subscription) {
        return jpaRepository.save(subscription);
    }

    @Override
    public Optional<OrganizationSubscriptionEntity> findByOrganizationId(UUID organizationId) {
        return jpaRepository.findByOrganizationIdAndDeletedAtIsNull(organizationId);
    }

    @Override
    public Optional<OrganizationSubscriptionEntity> lockByOrganizationId(UUID organizationId) {
        return jpaRepository.lockByOrganizationId(organizationId);
    }

    @Override
    public List<OrganizationSubscriptionEntity> findAll() {
        return jpaRepository.findAllByDeletedAtIsNull();
    }
}
