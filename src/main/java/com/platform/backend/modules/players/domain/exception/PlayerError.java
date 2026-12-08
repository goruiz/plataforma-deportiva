package com.platform.backend.modules.players.domain.exception;

/**
 * Why a change to a player was refused. The constant's name is the stable code clients receive as the {@code message} of
 * the 400, so they can show it in their own language.
 */
public enum PlayerError {
    /** Only a player who belongs to a team can be its captain. */
    CAPTAIN_REQUIRES_TEAM,

    /** A player has one team per organization: whoever already has one in the team's organization cannot join another with a code. */
    ALREADY_IN_TEAM,

    /** The player plays for several teams the caller sees and the request did not say which one it is about. */
    TEAM_REQUIRED,

    /** Only a player who belongs to a team can administer it. */
    TEAM_ADMIN_REQUIRES_TEAM,

    /** A person shared with another organization cannot be erased by one: it can only take them out of its own team. */
    PLAYS_FOR_ANOTHER_ORGANIZATION,

    /** The caller is not an administrator nor a team manager of that team, so its roster is not theirs to change (a 403). */
    NOT_ALLOWED_FOR_TEAM,

    /**
     * A team manager asked to invite someone the team's category will not admit. It does not say why (gender or age of a
     * person who is not theirs to know), only that the invitation is not possible.
     */
    CANNOT_INVITE
}
