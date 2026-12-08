package com.platform.backend.modules.events.domain.exception;

/**
 * Why an event request was refused. The constant's name is the stable code clients receive as the reason, so they can
 * show it in their own language.
 */
public enum EventError {
    /** The championship already has generated matches, so its format (how it is played) can no longer change. */
    FORMAT_LOCKED_BY_CHAMPIONSHIP,

    /** The state sent (to search, create or edit) is not one of the states an event can be in. */
    INVALID_STATUS,

    /** The event asks for fewer teams at most than at least: the minimum is above the maximum. */
    MIN_TEAMS_ABOVE_MAX_TEAMS,

    /** A complex the event is played in does not exist, or belongs to another organization. */
    SPORT_COMPLEX_NOT_FOUND
}
