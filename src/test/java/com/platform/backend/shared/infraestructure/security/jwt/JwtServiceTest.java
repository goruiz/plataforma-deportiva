package com.platform.backend.shared.infraestructure.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The session token carries only what the login chose, and a weak or missing secret is refused before any login. */
class JwtServiceTest {

    private static final String SECRET = "test-secret-key-long-enough-for-hmac-sha-256-signing";
    private static final String OTHER_SECRET = "another-secret-key-long-enough-for-hmac-sha-256";

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private JwtService serviceWith(String secret, Duration expiration) {
        return new JwtService(new JwtProperties(secret, expiration));
    }

    @Test
    void generateToken_whenParsedBack_thenItHasTheSubjectAndOnlyTheChosenClaims() {
        JwtService jwtService = serviceWith(SECRET, Duration.ofMinutes(1));
        String id = UUID.randomUUID().toString();

        Claims claims = jwtService.parse(jwtService.generateToken(Map.of(JwtClaims.ID, id), "juan@email.com"));

        assertThat(claims.getSubject()).isEqualTo("juan@email.com");
        assertThat(claims.keySet()).containsExactlyInAnyOrder(
                JwtClaims.ID, JwtClaims.ISSUED_AT_MILLIS, "sub", "iat", "exp");
        assertThat(claims.get(JwtClaims.ID)).isEqualTo(id);
    }

    @Test
    void generateToken_whenIssued_thenItCarriesTheExactMomentInMilliseconds() {
        JwtService jwtService = serviceWith(SECRET, Duration.ofMinutes(1));
        long before = System.currentTimeMillis();

        Claims claims = jwtService.parse(jwtService.generateToken(Map.of(), "juan@email.com"));

        long issuedAt = ((Number) claims.get(JwtClaims.ISSUED_AT_MILLIS)).longValue();
        assertThat(issuedAt).isBetween(before, System.currentTimeMillis());
    }

    @Test
    void parse_whenTheTokenIsExpired_thenItIsRefused() {
        JwtService jwtService = serviceWith(SECRET, Duration.ofSeconds(-1));
        String token = jwtService.generateToken(Map.of(), "juan@email.com");

        assertThatThrownBy(() -> jwtService.parse(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void parse_whenTheTokenWasSignedWithAnotherSecret_thenItIsRefused() {
        String token = serviceWith(OTHER_SECRET, Duration.ofMinutes(1)).generateToken(Map.of(), "juan@email.com");

        assertThatThrownBy(() -> serviceWith(SECRET, Duration.ofMinutes(1)).parse(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void properties_whenTheSecretIsShorterThanTheKeyNeeds_thenTheyAreInvalid() {
        assertThat(validator.validate(new JwtProperties("too-short", Duration.ofHours(1)))).hasSize(1);
    }

    @Test
    void properties_whenTheSecretIsBlankOrTheExpirationIsMissing_thenTheyAreInvalid() {
        assertThat(validator.validate(new JwtProperties(" ", Duration.ofHours(1)))).isNotEmpty();
        assertThat(validator.validate(new JwtProperties(SECRET, null))).hasSize(1);
    }

    @Test
    void properties_whenTheSecretIsLongEnough_thenTheyAreValid() {
        assertThat(validator.validate(new JwtProperties(SECRET, Duration.ofHours(1)))).isEmpty();
    }
}
