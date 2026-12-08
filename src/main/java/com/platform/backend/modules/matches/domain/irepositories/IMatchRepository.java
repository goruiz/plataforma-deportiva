package com.platform.backend.modules.matches.domain.irepositories;

import com.platform.backend.modules.matches.domain.entities.MatchesEntity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IMatchRepository {

    MatchesEntity save(MatchesEntity match);

    Optional<MatchesEntity> findById(UUID id);

    List<MatchesEntity> findAllActive();

    Optional<MatchesEntity> findActiveById(UUID id);

    /**
     * Like {@link #findActiveById} but locks the row until the end of the transaction, so whoever changes what depends
     * on the match (its events, for the limit of substitutions) waits for the one before instead of racing it.
     */
    Optional<MatchesEntity> findActiveByIdForUpdate(UUID id);

    /** The active matches with those ids that the caller sees, in one query. */
    List<MatchesEntity> findAllActiveByIds(Collection<UUID> ids);

    List<MatchesEntity> findAllActiveByEventId(UUID eventId);

    /** Whether the event has an active match that its championship generated (one with a stage), as opposed to one made by hand. */
    boolean existsActiveChampionshipMatchByEventId(UUID eventId);

    /** Active matches a team plays, as home or away, across every event, in date order. */
    List<MatchesEntity> findAllActiveByTeamId(UUID teamId);

    /** Active matches played in a court, in date order. */
    List<MatchesEntity> findAllActiveByCourtId(UUID courtId);

    /** Active matches played in a court that kick off at or after {@code from}, in date order. */
    List<MatchesEntity> findAllActiveByCourtIdFrom(UUID courtId, LocalDateTime from);

    /** Active matches played in a court that kick off on that day, in date order. */
    List<MatchesEntity> findAllActiveByCourtIdAndDate(UUID courtId, LocalDate date);

    /** Active matches in one of the statuses whose kick-off is at or before {@code kickOffLimit}. */
    List<MatchesEntity> findAllActiveByStatusInAndStartedBy(Collection<String> statuses, LocalDateTime kickOffLimit);

    List<MatchesEntity> findAllActiveByEventIdAndDate(UUID eventId, LocalDate date);

    void delete(MatchesEntity match);

    void hardDelete(MatchesEntity match);
}
