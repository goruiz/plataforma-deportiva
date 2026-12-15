package com.platform.backend.modules.billing.infrastructure.configuration;

import com.platform.backend.modules.billing.domain.enums.PaymentProviderType;
import com.platform.backend.modules.billing.domain.models.PlanLimits;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Plans and prices, from {@code app.billing.*}: nothing about what is charged or allowed lives in the code.
 *
 * @param panelUrl   the admin panel; Payphone sends the buyer back to {@code panelUrl + returnPath}
 * @param provider   {@code simulated} or {@code payphone}
 */
@ConfigurationProperties(prefix = "app.billing")
public record BillingProperties(int trialMonths, int periodDays, int graceDays, int priceCents, String currency,
                                int freeMaxActiveEvents, int freeMaxTeamsPerEvent, int pendingExpirationMinutes,
                                String panelUrl, String returnPath, @DefaultValue("simulated") String provider,
                                @DefaultValue Payphone payphone) {

    /** @param baseUrl the Payphone API host; {@code token} and {@code storeId} come from the Payphone Developer application */
    public record Payphone(@DefaultValue("https://pay.payphonetodoesposible.com") String baseUrl, String token,
                           String storeId) {}

    public PlanLimits freeLimits() {
        return new PlanLimits(freeMaxActiveEvents, freeMaxTeamsPerEvent);
    }

    public PaymentProviderType providerType() {
        return PaymentProviderType.valueOf(provider.trim().toUpperCase());
    }
}
