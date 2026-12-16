package com.platform.backend.modules.users.domain.exception;

/**
 * Why a list of accounts was refused. The constant's name is the stable code clients receive as the reason, so they can
 * show it in their own language.
 */
public enum UserListError {
    /** {@code organization} is neither an organization's id nor {@code PLATFORM}. */
    INVALID_ORGANIZATION
}
