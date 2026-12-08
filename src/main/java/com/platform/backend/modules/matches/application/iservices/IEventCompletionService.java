package com.platform.backend.modules.matches.application.iservices;

import java.util.UUID;

/** Closes an event when what it was for is over, so nobody has to remember to mark it as finished. */
public interface IEventCompletionService {

    /**
     * Marks the event as finished when its championship has nothing left to play: every phase of its format is decided
     * (the final result, and the tie-break of a final that ended level, are in). It does nothing for an event that is
     * already finished or cancelled, one whose format has no rules (it finishes with its dates) or a championship that is
     * still running. The caller has already checked that whoever asks may manage the event.
     */
    void finishEventIfChampionshipIsOver(UUID eventId);
}
