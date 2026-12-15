package com.platform.backend.modules.billing.infrastructure.configuration;

import com.platform.backend.modules.billing.domain.enums.PaymentProviderType;
import com.platform.backend.modules.billing.domain.models.CheckoutRequest;
import com.platform.backend.modules.billing.domain.models.PaymentCheckout;
import com.platform.backend.modules.billing.domain.models.PaymentConfirmation;
import com.platform.backend.modules.billing.domain.providers.PaymentProvider;
import com.platform.backend.modules.billing.infrastructure.providers.PayphonePaymentProvider;
import com.platform.backend.modules.billing.infrastructure.providers.SimulatedPaymentProvider;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * The provider the rest of billing talks to: whichever {@code app.billing.provider} names. Choosing Payphone without its
 * credentials stops the startup, so a payment never fails for a forgotten variable in the middle of a customer's checkout.
 */
@Primary
@Component
public class ActivePaymentProvider implements PaymentProvider {

    private final PaymentProvider chosen;
    private final BillingProperties properties;

    public ActivePaymentProvider(BillingProperties properties, SimulatedPaymentProvider simulated,
                                 PayphonePaymentProvider payphone) {
        this.properties = properties;
        this.chosen = properties.providerType() == PaymentProviderType.PAYPHONE ? payphone : simulated;
    }

    @PostConstruct
    void requireCredentials() {
        BillingProperties.Payphone payphone = properties.payphone();
        if (chosen.type() == PaymentProviderType.PAYPHONE
                && (!StringUtils.hasText(payphone.token()) || !StringUtils.hasText(payphone.storeId()))) {
            throw new IllegalStateException("app.billing.provider=payphone needs PAYPHONE_TOKEN and PAYPHONE_STORE_ID");
        }
    }

    @Override
    public PaymentProviderType type() {
        return chosen.type();
    }

    @Override
    public PaymentCheckout prepare(CheckoutRequest request) {
        return chosen.prepare(request);
    }

    @Override
    public PaymentConfirmation confirm(String providerTransactionId, String clientTransactionId) {
        return chosen.confirm(providerTransactionId, clientTransactionId);
    }
}
