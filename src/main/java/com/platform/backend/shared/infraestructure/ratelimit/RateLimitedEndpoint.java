package com.platform.backend.shared.infraestructure.ratelimit;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * The requests that can be used to guess a secret (a password, a team code), to create accounts in bulk or to make the
 * server send email. Each one has its own allowance per client, configured under {@code app.rate-limit.limits.<name>}
 * with the name of the constant in kebab case ({@code forgot-password}).
 */
@Getter
@RequiredArgsConstructor
public enum RateLimitedEndpoint {
    LOGIN("/users/auth/login"),
    REGISTER("/users/auth/register"),
    PLAYER_REGISTER("/players/auth/register"),
    FORGOT_PASSWORD("/users/auth/forgot-password"),
    RESET_PASSWORD("/users/auth/reset-password"),
    RESEND_VERIFICATION("/users/auth/resend-verification"),
    DELETE_ACCOUNT("/users/auth/delete-account"),
    JOIN_BY_CODE("/players/join-by-code");

    /** The path of the request, without the context path. */
    private final String path;
}
