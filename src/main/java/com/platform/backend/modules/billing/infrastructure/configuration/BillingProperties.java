package com.platform.backend.modules.billing.infrastructure.configuration;

import com.platform.backend.modules.billing.domain.enums.PaymentProviderType;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Billing settings from {@code app.billing.*}. What a plan costs and allows is not here: the platform owner edits it in
 * the database (see {@code billing_plans}); the price and limits in the properties file only seed that table.
 *
 * @param panelUrl   the admin panel; Payphone sends the buyer back to {@code panelUrl + returnPath}
 * @param provider   {@code simulated} or {@code payphone}
 */
@ConfigurationProperties(prefix = "app.billing")
public record BillingProperties(int trialMonths, int graceDays, int pendingExpirationMinutes,
                                String panelUrl, String returnPath, @DefaultValue("simulated") String provider,
                                @DefaultValue Payphone payphone) {

    /** @param baseUrl the Payphone API host; {@code token} and {@code storeId} come from the Payphone Developer application */
    public record Payphone(@DefaultValue("https://pay.payphonetodoesposible.com") String baseUrl, String token,
                           String storeId) {}

    public PaymentProviderType providerType() {
        return PaymentProviderType.valueOf(provider.trim().toUpperCase());
    }
}
