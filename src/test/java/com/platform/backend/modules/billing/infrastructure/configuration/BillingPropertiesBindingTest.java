package com.platform.backend.modules.billing.infrastructure.configuration;

import com.platform.backend.modules.billing.domain.enums.PlanTier;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/** The settings are read from {@code app.billing.*}; this guards that every value arrives. */
class BillingPropertiesBindingTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(BillingConfig.class)
            .withPropertyValues(
                    "app.billing.trial-months=3",
                    "app.billing.trial-plan=BASIC",
                    "app.billing.grace-days=3",
                    "app.billing.payment-instructions=Transferencia a la cuenta 123");

    @Test
    void properties_areBound() {
        contextRunner.run(context -> {
            BillingProperties properties = context.getBean(BillingProperties.class);

            assertThat(properties.trialMonths()).isEqualTo(3);
            assertThat(properties.trialPlan()).isEqualTo(PlanTier.BASIC);
            assertThat(properties.graceDays()).isEqualTo(3);
            assertThat(properties.paymentInstructions()).isEqualTo("Transferencia a la cuenta 123");
        });
    }
}
