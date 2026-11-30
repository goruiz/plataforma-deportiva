package com.platform.backend.shared.infraestructure.ratelimit;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.Map;

/**
 * The allowances of {@link RateLimitedEndpoint}, from {@code app.rate-limit.*}. A missing one stops the startup, so an
 * endpoint can never go unlimited by a forgotten property.
 *
 * @param limits          how many requests each endpoint accepts from one client, per window
 * @param cleanupInterval how often the clients that have not asked for longer than their window are forgotten
 */
@Validated
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(@NotNull @Valid Map<RateLimitedEndpoint, Limit> limits,
                                  @NotNull Duration cleanupInterval) {

    public RateLimitProperties {
        if (limits != null) {
            for (RateLimitedEndpoint endpoint : RateLimitedEndpoint.values()) {
                if (!limits.containsKey(endpoint)) {
                    throw new IllegalStateException("Missing property app.rate-limit.limits." + endpoint.name());
                }
            }
        }
    }

    /** @param capacity requests accepted per window; @param window how long until the allowance is full again */
    public record Limit(@Min(1) int capacity, @NotNull Duration window) {}
}
