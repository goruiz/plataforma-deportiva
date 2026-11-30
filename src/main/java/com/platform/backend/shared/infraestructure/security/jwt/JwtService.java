package com.platform.backend.shared.infraestructure.security.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

/**
 * Signs the session tokens and reads them back. A token only carries the claims the login chooses ({@link JwtClaims}),
 * never a whole entity.
 */
@Service
@EnableConfigurationProperties(JwtProperties.class)
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMillis;

    public JwtService(JwtProperties properties) {
        this.signingKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
        this.expirationMillis = properties.expiration().toMillis();
    }

    public String generateToken(Map<String, Object> claims, String subject) {
        long issuedAtMillis = System.currentTimeMillis();
        return Jwts.builder()
                .claims(claims)
                .claim(JwtClaims.ISSUED_AT_MILLIS, issuedAtMillis)
                .subject(subject)
                .issuedAt(new Date(issuedAtMillis))
                .expiration(new Date(issuedAtMillis + expirationMillis))
                .signWith(signingKey)
                .compact();
    }

    /**
     * Verifies the signature and the expiry and answers the claims: one parse per request, so what is checked is
     * exactly what is read. A token that is expired, malformed or badly signed throws a {@code JwtException}.
     */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
