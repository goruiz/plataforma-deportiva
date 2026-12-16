package com.platform.backend.modules.billing.infrastructure.configuration;

import com.platform.backend.modules.billing.application.iservices.IPlanOverageService;
import com.platform.backend.modules.billing.domain.exception.PlanLockError;
import com.platform.backend.shared.domain.security.CallerPrincipal;
import com.platform.backend.shared.domain.tenancy.TenantPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Applies what a plan that ended or went down leaves locked (see {@link IPlanOverageService}), before the endpoint runs:
 * <ul>
 *   <li>An administrator over the plan's limit can only read: every change is refused with {@code PLAN_ADMIN_LOCKED},
 *       except paying (billing) and managing their own account (login, password).</li>
 *   <li>Nobody changes a locked event or complex (except deleting it, to free its place): {@code PLAN_ITEM_LOCKED}.</li>
 *   <li>A player gets nothing of a locked event (its teams, matches, standings…): {@code EVENT_UNAVAILABLE}, with no word of plans.</li>
 * </ul>
 * The platform owner and code without a user are never limited. The checks that depend on the body of a request (enrolling
 * a team, creating a match) are in their services.
 */
@Component
@RequiredArgsConstructor
public class PlanLockInterceptor implements HandlerInterceptor {

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    /** What a locked administrator keeps: paying and looking after their own account. */
    private static final List<String> ADMINISTRATOR_EXEMPT_PREFIXES = List.of("/billing", "/users/auth");

    private final IPlanOverageService planOverageService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof TenantPrincipal tenant)
                || !(authentication.getPrincipal() instanceof CallerPrincipal caller) || tenant.isPlatformOwner()) {
            return true;
        }
        String method = request.getMethod();
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (tenant.isAdministrator()) {
            checkAdministrator(tenant, caller, method, path);
        } else {
            checkPlayer(path);
        }
        return true;
    }

    private void checkAdministrator(TenantPrincipal tenant, CallerPrincipal caller, String method, String path) {
        if (READ_METHODS.contains(method) || tenant.getOrganizationId() == null) {
            return;
        }
        boolean exempt = ADMINISTRATOR_EXEMPT_PREFIXES.stream().anyMatch(path::startsWith);
        if (!exempt && planOverageService.isAdministratorLocked(caller.getId(), tenant.getOrganizationId())) {
            throw deny(PlanLockError.PLAN_ADMIN_LOCKED);
        }
        Optional<PlanLockedRoute.Match> item = PlanLockedRoute.find(path);
        if (item.isPresent() && !item.get().route().allowsAdministratorMethod(method) && isLocked(item.get())) {
            throw deny(PlanLockError.PLAN_ITEM_LOCKED);
        }
    }

    private void checkPlayer(String path) {
        Optional<PlanLockedRoute.Match> item = PlanLockedRoute.find(path);
        if (item.isPresent() && item.get().route().blocksPlayersWhenLocked() && isLocked(item.get())) {
            throw deny(PlanLockError.EVENT_UNAVAILABLE);
        }
    }

    private boolean isLocked(PlanLockedRoute.Match item) {
        UUID id = item.id();
        return switch (item.route().target()) {
            case EVENT -> planOverageService.isEventLocked(id);
            case MATCH -> planOverageService.findEventIdOfMatch(id).map(planOverageService::isEventLocked).orElse(false);
            case SPORT_COMPLEX -> planOverageService.isSportComplexLocked(id);
        };
    }

    private static AccessDeniedException deny(PlanLockError error) {
        return new AccessDeniedException(error.name());
    }
}
