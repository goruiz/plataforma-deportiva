package com.platform.backend.shared.infraestructure.security.jwt;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * How the tokens are signed and how long they last, from {@code jwt.*}. A missing or weak secret stops the startup
 * with the property that is wrong, instead of failing on the first login.
 *
 * @param secret     the HMAC key; HS256 needs at least 256 bits, so 32 characters
 * @param expiration how long a token works; a bare number is read as milliseconds
 */
@Validated
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(@NotBlank @Size(min = JwtProperties.MIN_SECRET_LENGTH) String secret,
                            @NotNull Duration expiration) {

    public static final int MIN_SECRET_LENGTH = 32;
}
