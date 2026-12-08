package com.platform.backend.modules.teams.domain.exception;

/**
 * Why a team could not be enrolled in an event. The constant's name is the stable code clients receive as the reason
 * (in the field that explains it: {@code teamId} or {@code eventId}), so they can show it in their own language.
 */
public enum TeamEventError {
    /** The team is already enrolled in the event; a team plays an event once. */
    TEAM_ALREADY_REGISTERED,

    /** The event is finished or cancelled: it takes no more teams. */
    EVENT_NOT_OPEN,

    /** The event already has as many teams as it admits at most. */
    EVENT_FULL,

    /** The championship already generated the event's matches, and a team added now would not be in its calendar or bracket. */
    CHAMPIONSHIP_ALREADY_GENERATED,

    /** The event is open only to some categories and the team's is not one of them (or the team has none). */
    TEAM_CATEGORY_NOT_ALLOWED
}
