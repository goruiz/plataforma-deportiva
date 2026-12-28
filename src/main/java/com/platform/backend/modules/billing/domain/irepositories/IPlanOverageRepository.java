package com.platform.backend.modules.billing.domain.irepositories;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * What the plan needs to know about what an organization already has, oldest first, whoever asks: these reads must not
 * depend on the organization the caller sees (a player checks the event of another organization that is public).
 */
public interface IPlanOverageRepository {

    /** An upcoming or ongoing event and the structure of its format (null when it has none). */
    record OngoingEvent(UUID id, String formatStructure) {}

    List<OngoingEvent> findOngoingEventsOldestFirst(UUID organizationId);

    /** The active teams of the organization, oldest first. */
    List<UUID> findActiveTeamIdsOldestFirst(UUID organizationId);

    /** The registrations of the event that belong to any of the teams. */
    List<UUID> findRegistrationIdsOfTeams(UUID eventId, Collection<UUID> teamIds);

    List<UUID> findAdministratorIdsOldestFirst(UUID organizationId, UUID administratorRoleId);

    List<UUID> findSportComplexIdsOldestFirst(UUID organizationId);

    /** The registrations of the event (a team in it), oldest first. */
    List<UUID> findRegistrationIdsOldestFirst(UUID eventId);

    /** How many teams each upcoming or ongoing event of the organization has. */
    Map<UUID, Long> countRegistrationsOfOngoingEvents(UUID organizationId);

    Optional<UUID> findOrganizationIdOfEvent(UUID eventId);

    Optional<UUID> findEventIdOfMatch(UUID matchId);

    Optional<UUID> findOrganizationIdOfSportComplex(UUID sportComplexId);
}
