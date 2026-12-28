package com.platform.backend.modules.billing.infrastructure.persistence.repositories;

import com.platform.backend.modules.billing.domain.irepositories.IPlanOverageRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Native queries on purpose: they skip the organization filter, and what is asked is always about one given
 * organization (or about a record the caller may only see because it is public). Ties in the creation time are broken
 * by id so the order never changes between two requests.
 */
@Repository
public class PlanOverageRepository implements IPlanOverageRepository {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<OngoingEvent> findOngoingEventsOldestFirst(UUID organizationId) {
        List<?> rows = entityManager.createNativeQuery("""
                        SELECT e.id, f.structure FROM events e
                        LEFT JOIN events_formats f ON f.id = e.id_event_format
                        WHERE e.organization_id = :organizationId AND e.deleted_at IS NULL
                          AND e.status IN ('UPCOMING', 'ACTIVE')
                        ORDER BY e.created_at, e.id
                        """)
                .setParameter("organizationId", organizationId)
                .getResultList();
        return rows.stream()
                .map(row -> (Object[]) row)
                .map(row -> new OngoingEvent((UUID) row[0], (String) row[1]))
                .toList();
    }

    @Override
    public List<UUID> findActiveTeamIdsOldestFirst(UUID organizationId) {
        return idsOf("""
                SELECT id FROM teams
                WHERE organization_id = :organizationId AND deleted_at IS NULL
                  AND status IS DISTINCT FROM 'INACTIVE'
                ORDER BY created_at, id
                """, Map.of("organizationId", organizationId));
    }

    @Override
    public List<UUID> findRegistrationIdsOfTeams(UUID eventId, Collection<UUID> teamIds) {
        return idsOf("""
                SELECT id FROM teams_events
                WHERE event_id = :eventId AND deleted_at IS NULL AND team_id IN (:teamIds)
                """, Map.of("eventId", eventId, "teamIds", teamIds));
    }

    @Override
    public List<UUID> findAdministratorIdsOldestFirst(UUID organizationId, UUID administratorRoleId) {
        return idsOf("""
                SELECT u.id FROM users u
                WHERE u.organization_id = :organizationId AND u.deleted_at IS NULL
                  AND EXISTS (SELECT 1 FROM users_roles ur
                              WHERE ur.id_user = u.id AND ur.deleted_at IS NULL AND ur.id_role = :roleId)
                ORDER BY u.created_at, u.id
                """, Map.of("organizationId", organizationId, "roleId", administratorRoleId));
    }

    @Override
    public List<UUID> findSportComplexIdsOldestFirst(UUID organizationId) {
        return idsOf("""
                SELECT id FROM sport_complexes
                WHERE organization_id = :organizationId AND deleted_at IS NULL
                ORDER BY created_at, id
                """, Map.of("organizationId", organizationId));
    }

    @Override
    public List<UUID> findRegistrationIdsOldestFirst(UUID eventId) {
        return idsOf("""
                SELECT id FROM teams_events
                WHERE event_id = :eventId AND deleted_at IS NULL
                ORDER BY created_at, id
                """, Map.of("eventId", eventId));
    }

    @Override
    public Map<UUID, Long> countRegistrationsOfOngoingEvents(UUID organizationId) {
        List<?> rows = entityManager.createNativeQuery("""
                        SELECT e.id, COUNT(te.id) FROM events e
                        LEFT JOIN teams_events te ON te.event_id = e.id AND te.deleted_at IS NULL
                        WHERE e.organization_id = :organizationId AND e.deleted_at IS NULL
                          AND e.status IN ('UPCOMING', 'ACTIVE')
                        GROUP BY e.id
                        """)
                .setParameter("organizationId", organizationId)
                .getResultList();
        Map<UUID, Long> counts = new HashMap<>();
        for (Object row : rows) {
            Object[] columns = (Object[]) row;
            counts.put((UUID) columns[0], ((Number) columns[1]).longValue());
        }
        return counts;
    }

    @Override
    public Optional<UUID> findOrganizationIdOfEvent(UUID eventId) {
        return firstIdOf("SELECT organization_id FROM events WHERE id = :id AND deleted_at IS NULL", eventId);
    }

    @Override
    public Optional<UUID> findEventIdOfMatch(UUID matchId) {
        return firstIdOf("SELECT event_id FROM matches WHERE id = :id AND deleted_at IS NULL", matchId);
    }

    @Override
    public Optional<UUID> findOrganizationIdOfSportComplex(UUID sportComplexId) {
        return firstIdOf("SELECT organization_id FROM sport_complexes WHERE id = :id AND deleted_at IS NULL", sportComplexId);
    }

    private List<UUID> idsOf(String sql, Map<String, Object> parameters) {
        var query = entityManager.createNativeQuery(sql);
        parameters.forEach(query::setParameter);
        List<?> rows = query.getResultList();
        return rows.stream().map(UUID.class::cast).toList();
    }

    private Optional<UUID> firstIdOf(String sql, UUID id) {
        List<?> rows = entityManager.createNativeQuery(sql).setParameter("id", id).getResultList();
        return rows.stream().filter(UUID.class::isInstance).map(UUID.class::cast).findFirst();
    }
}
