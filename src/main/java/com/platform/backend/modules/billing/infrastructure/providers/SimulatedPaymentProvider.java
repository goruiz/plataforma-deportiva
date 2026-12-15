package com.platform.backend.modules.billing.infrastructure.providers;

import com.platform.backend.modules.billing.domain.enums.PaymentProviderType;
import com.platform.backend.modules.billing.domain.models.CheckoutRequest;
import com.platform.backend.modules.billing.domain.models.PaymentCheckout;
import com.platform.backend.modules.billing.domain.models.PaymentConfirmation;
import com.platform.backend.modules.billing.domain.providers.PaymentProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Charges nothing: "the checkout" is the return address itself, so the buyer comes straight back and the payment is
 * approved. It lets the whole flow (plans, limits, panels) be developed and tried without a provider account.
 * Never use it in production: anybody could "pay" for free.
 */
@Component
public class SimulatedPaymentProvider implements PaymentProvider {

    private static final String SIMULATED_TRANSACTION_ID = "1";
    private static final String UNKNOWN_PAYMENT = "UNKNOWN_PAYMENT";

    /** The amount of each payment started, to answer like a real provider would; it is forgotten on restart. */
    private final Map<String, Integer> amountsByClientTransactionId = new ConcurrentHashMap<>();

    @Override
    public PaymentProviderType type() {
        return PaymentProviderType.SIMULATED;
    }

    @Override
    public PaymentCheckout prepare(CheckoutRequest request) {
        amountsByClientTransactionId.put(request.clientTransactionId(), request.amountCents());
        String checkoutUrl = UriComponentsBuilder.fromUriString(request.responseUrl())
                .queryParam("id", SIMULATED_TRANSACTION_ID)
                .queryParam("clientTransactionId", request.clientTransactionId())
                .build().toUriString();
        return new PaymentCheckout("SIM-" + request.clientTransactionId(), checkoutUrl);
    }

    @Override
    public PaymentConfirmation confirm(String providerTransactionId, String clientTransactionId) {
        Integer amountCents = amountsByClientTransactionId.get(clientTransactionId);
        if (amountCents == null) {
            return new PaymentConfirmation(false, 0, providerTransactionId, UNKNOWN_PAYMENT);
        }
        return new PaymentConfirmation(true, amountCents, "SIM-" + providerTransactionId, null);
    }
}
