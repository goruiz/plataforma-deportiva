package com.platform.backend.modules.billing.domain.irepositories;

import com.platform.backend.modules.billing.domain.entities.PaymentEntity;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.domain.pagination.PageResult;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface IPaymentRepository {

    PaymentEntity save(PaymentEntity payment);

    /** Locks the payment's row until the transaction ends, so the same payment is never applied twice. */
    Optional<PaymentEntity> lockByClientTransactionId(String clientTransactionId);

    /** Newest first; a null organization or status means "any". */
    PageResult<PaymentEntity> search(UUID organizationId, PaymentStatus status, PageQuery pageQuery);

    /** When each organization last paid, for the owner's overview. */
    Map<UUID, LocalDateTime> lastPaidAtByOrganization();

    /** Marks as expired the pending payments created before {@code cutoff}; returns how many. */
    int expirePendingCreatedBefore(LocalDateTime cutoff);
}
