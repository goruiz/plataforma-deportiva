package com.platform.backend.modules.billing.domain.providers;

import com.platform.backend.modules.billing.domain.enums.PaymentProviderType;
import com.platform.backend.modules.billing.domain.models.CheckoutRequest;
import com.platform.backend.modules.billing.domain.models.PaymentCheckout;
import com.platform.backend.modules.billing.domain.models.PaymentConfirmation;

/**
 * The company that charges (Payphone today). The rest of billing only knows this interface, so changing the provider
 * is replacing one class and a property, not rewriting the flow.
 */
public interface PaymentProvider {

    PaymentProviderType type();

    /** Starts a payment and says where the buyer must go to pay it. */
    PaymentCheckout prepare(CheckoutRequest request);

    /**
     * Asks the provider what happened to a payment, once the buyer came back. {@code providerTransactionId} is the id the
     * provider put in the address the buyer returned to; it is not the one {@link #prepare} answered with.
     */
    PaymentConfirmation confirm(String providerTransactionId, String clientTransactionId);
}
