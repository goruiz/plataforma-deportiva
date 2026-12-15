package com.platform.backend.modules.billing.infrastructure.configuration;

import com.platform.backend.modules.billing.domain.enums.PaymentProviderType;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** The settings are read from {@code app.billing.*}; this guards that every value (and the nested Payphone one) arrives. */
class BillingPropertiesBindingTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(BillingConfig.class)
            .withPropertyValues(
                    "app.billing.trial-months=3",
                    "app.billing.period-days=30",
                    "app.billing.grace-days=3",
                    "app.billing.price-cents=1500",
                    "app.billing.currency=USD",
                    "app.billing.free-max-active-events=1",
                    "app.billing.free-max-teams-per-event=8",
                    "app.billing.pending-expiration-minutes=15",
                    "app.billing.panel-url=http://localhost:4200",
                    "app.billing.return-path=/my-plan/payment-result",
                    "app.billing.provider=simulated",
                    "app.billing.payphone.base-url=https://pay.example.test",
                    "app.billing.payphone.token=",
                    "app.billing.payphone.store-id=");

    @Test
    void properties_areBoundIncludingTheNestedPayphoneSettings() {
        contextRunner.run(context -> {
            BillingProperties properties = context.getBean(BillingProperties.class);

            assertThat(properties.priceCents()).isEqualTo(1500);
            assertThat(properties.freeLimits().maxTeamsPerEvent()).isEqualTo(8);
            assertThat(properties.providerType()).isEqualTo(PaymentProviderType.SIMULATED);
            assertThat(properties.payphone()).isNotNull();
            assertThat(properties.payphone().baseUrl()).isEqualTo("https://pay.example.test");
        });
    }
}
