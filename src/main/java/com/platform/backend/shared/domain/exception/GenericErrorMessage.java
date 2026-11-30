package com.platform.backend.shared.domain.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * The message of an error response that must not say more than this: the real cause stays in the server log, because
 * an exception's own text can carry SQL, class names or paths.
 */
@Getter
@RequiredArgsConstructor
public enum GenericErrorMessage {
    INTERNAL_ERROR("Internal server error"),
    BODY_UNREADABLE("The request body is missing or is not valid JSON"),
    METHOD_NOT_ALLOWED("This method is not allowed for this resource"),
    MEDIA_TYPE_NOT_SUPPORTED("The content type of the request is not supported"),
    RESOURCE_NOT_FOUND("Resource not found"),
    AUTHENTICATION_REQUIRED("Authentication is required or the session has expired"),
    TOO_MANY_REQUESTS("Too many requests. Please try again later."),
    DATA_CONFLICT("The data conflicts with an existing resource or breaks an integrity rule");

    private final String text;
}
