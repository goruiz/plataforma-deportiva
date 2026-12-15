package com.platform.backend.modules.billing.infrastructure.persistence.jpa;

import com.platform.backend.modules.billing.domain.entities.OrganizationSubscriptionEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SubscriptionsJpaRepository extends JpaRepository<OrganizationSubscriptionEntity, UUID> {

    Optional<OrganizationSubscriptionEntity> findByOrganizationIdAndDeletedAtIsNull(UUID organizationId);

    List<OrganizationSubscriptionEntity> findAllByDeletedAtIsNull();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from OrganizationSubscriptionEntity s where s.organizationId = :organizationId and s.deletedAt is null")
    Optional<OrganizationSubscriptionEntity> lockByOrganizationId(@Param("organizationId") UUID organizationId);
}
