package com.platform.backend.modules.billing.domain.irepositories;

import com.platform.backend.modules.billing.domain.entities.PaymentEntity;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.domain.pagination.PageResult;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

public interface IPaymentRepository {

    PaymentEntity save(PaymentEntity payment);

    /** Newest first; a null organization or status means "any". */
    PageResult<PaymentEntity> search(UUID organizationId, PaymentStatus status, PageQuery pageQuery);

    /** When each organization last paid, for the owner's overview. */
    Map<UUID, LocalDateTime> lastPaidAtByOrganization();
}
