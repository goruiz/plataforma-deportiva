package com.platform.backend.modules.billing.infrastructure.persistence.repositories;

import com.platform.backend.modules.billing.domain.entities.PaymentEntity;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.modules.billing.domain.irepositories.IPaymentRepository;
import com.platform.backend.modules.billing.infrastructure.persistence.jpa.PaymentsJpaRepository;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.domain.pagination.PageResult;
import com.platform.backend.shared.infraestructure.pagination.SpringPagination;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class PaymentRepository implements IPaymentRepository {

    private final PaymentsJpaRepository jpaRepository;

    @Override
    public PaymentEntity save(PaymentEntity payment) {
        return jpaRepository.save(payment);
    }

    @Override
    public Optional<PaymentEntity> lockByClientTransactionId(String clientTransactionId) {
        return jpaRepository.lockByClientTransactionId(clientTransactionId);
    }

    @Override
    public PageResult<PaymentEntity> search(UUID organizationId, PaymentStatus status, PageQuery pageQuery) {
        Specification<PaymentEntity> filter = (root, query, builder) -> builder.isNull(root.get("deletedAt"));
        if (organizationId != null) {
            filter = filter.and((root, query, builder) -> builder.equal(root.get("organizationId"), organizationId));
        }
        if (status != null) {
            filter = filter.and((root, query, builder) -> builder.equal(root.get("status"), status));
        }
        Page<PaymentEntity> page = jpaRepository.findAll(filter,
                SpringPagination.toPageable(pageQuery, Sort.by(Sort.Direction.DESC, "createdAt")));
        return SpringPagination.toResult(page, pageQuery);
    }

    @Override
    public Map<UUID, LocalDateTime> lastPaidAtByOrganization() {
        Map<UUID, LocalDateTime> lastPaidAt = new HashMap<>();
        for (Object[] row : jpaRepository.lastPaidAtByOrganization(PaymentStatus.PAID)) {
            lastPaidAt.put((UUID) row[0], (LocalDateTime) row[1]);
        }
        return lastPaidAt;
    }

    @Override
    public int expirePendingCreatedBefore(LocalDateTime cutoff) {
        return jpaRepository.expirePending(PaymentStatus.PENDING, PaymentStatus.EXPIRED, cutoff,
                LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
    }
}
