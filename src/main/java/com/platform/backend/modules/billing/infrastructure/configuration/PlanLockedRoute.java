package com.platform.backend.modules.billing.infrastructure.configuration;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.util.AntPathMatcher;

/**
 * The endpoints that act on one event, one match or one sport complex through an id in their path, and how each of
 * them is treated when that item is locked by the plan. The routes are tried in order and the first whose id is a real
 * id (a UUID) wins, so {@code /events/search} or {@code /matches/mine} never read as an item.
 */
enum PlanLockedRoute {

    /** The event itself: it can be read, and deleted to free its place; nothing else of it can be changed. */
    EVENT("/events/{id}", Target.EVENT, false, Set.of("DELETE")),
    EVENT_DETAILS("/events/{id}/**", Target.EVENT, true, Set.of()),
    EVENT_MATCHES("/matches/by-event/{id}/**", Target.EVENT, true, Set.of()),
    EVENT_TEAMS("/teams-events/by-event/{id}", Target.EVENT, true, Set.of()),
    MATCH("/matches/{id}/**", Target.MATCH, true, Set.of()),
    MATCH_EVENTS("/match-events/by-match/{id}", Target.MATCH, true, Set.of()),
    /** A complex: players do not notice it, and an administrator can only delete it to free its place. */
    SPORT_COMPLEX("/sport-complexes/{id}", Target.SPORT_COMPLEX, false, Set.of("DELETE"));

    enum Target { EVENT, MATCH, SPORT_COMPLEX }

    /** The item a request is about. */
    record Match(PlanLockedRoute route, UUID id) {}

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();
    private static final String ID_VARIABLE = "id";

    private final String pattern;
    private final Target target;
    private final boolean blocksPlayersWhenLocked;
    private final Set<String> methodsAlwaysAllowedToAdministrators;

    PlanLockedRoute(String pattern, Target target, boolean blocksPlayersWhenLocked,
                    Set<String> methodsAlwaysAllowedToAdministrators) {
        this.pattern = pattern;
        this.target = target;
        this.blocksPlayersWhenLocked = blocksPlayersWhenLocked;
        this.methodsAlwaysAllowedToAdministrators = methodsAlwaysAllowedToAdministrators;
    }

    Target target() {
        return target;
    }

    boolean blocksPlayersWhenLocked() {
        return blocksPlayersWhenLocked;
    }

    boolean allowsAdministratorMethod(String method) {
        return methodsAlwaysAllowedToAdministrators.contains(method);
    }

    static Optional<Match> find(String path) {
        for (PlanLockedRoute route : values()) {
            if (!PATH_MATCHER.match(route.pattern, path)) {
                continue;
            }
            String idText = PATH_MATCHER.extractUriTemplateVariables(route.pattern, path).get(ID_VARIABLE);
            Optional<UUID> id = parseId(idText);
            if (id.isPresent()) {
                return Optional.of(new Match(route, id.get()));
            }
        }
        return Optional.empty();
    }

    private static Optional<UUID> parseId(String text) {
        try {
            return Optional.of(UUID.fromString(text));
        } catch (IllegalArgumentException | NullPointerException ex) {
            return Optional.empty();
        }
    }
}
