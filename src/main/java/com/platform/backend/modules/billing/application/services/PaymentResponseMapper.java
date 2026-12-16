package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.domain.entities.PaymentEntity;
import com.platform.backend.modules.billing.presentation.responses.PaymentResponse.PaymentResponse;
import org.springframework.stereotype.Component;

@Component
public class PaymentResponseMapper {

    /** {@code organizationName} is null where the reader already knows whose payment it is. */
    public PaymentResponse toResponse(PaymentEntity payment, String organizationName) {
        return new PaymentResponse(payment.getId(), payment.getOrganizationId(), organizationName,
                payment.getAmountCents(), payment.getCurrency(), payment.getPeriodDays(), payment.getStatus(),
                payment.getProvider(), payment.getClientTransactionId(), payment.getFailureReason(),
                payment.getNote(), payment.getPlanTier(), payment.getPaidAt(), payment.getCreatedAt());
    }
}
