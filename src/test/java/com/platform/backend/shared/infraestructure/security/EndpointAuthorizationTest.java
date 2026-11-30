package com.platform.backend.shared.infraestructure.security;

import com.platform.backend.modules.matches.presentation.controllers.MatchDetailsController;
import com.platform.backend.modules.menu.presentation.controllers.MenuController;
import com.platform.backend.modules.menu.presentation.controllers.RolesMenuController;
import com.platform.backend.modules.users.presentation.controllers.UsersRolesController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Which endpoints must never be reachable by any signed-in account. The rule is read from the annotations, so a new
 * controller that forgets it fails here instead of reaching production.
 */
class EndpointAuthorizationTest {

    private static final String BASE_PACKAGE = "com.platform.backend";
    private static final String HARD_DELETE_PATH_FRAGMENT = "/hard";

    private List<Class<?>> allControllers() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        List<Class<?>> controllers = new ArrayList<>();
        for (BeanDefinition definition : scanner.findCandidateComponents(BASE_PACKAGE)) {
            controllers.add(Class.forName(definition.getBeanClassName()));
        }
        return controllers;
    }

    private boolean isHardDelete(Method method) {
        DeleteMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, DeleteMapping.class);
        return mapping != null && Arrays.stream(mapping.value()).anyMatch(path -> path.contains(HARD_DELETE_PATH_FRAGMENT));
    }

    private PreAuthorize ruleOf(Class<?> controller, Method method) {
        PreAuthorize onMethod = AnnotatedElementUtils.findMergedAnnotation(method, PreAuthorize.class);
        return onMethod != null ? onMethod : AnnotatedElementUtils.findMergedAnnotation(controller, PreAuthorize.class);
    }

    private PreAuthorize ruleOfMethodNamed(Class<?> controller, String methodName) {
        return Arrays.stream(controller.getDeclaredMethods())
                .filter(method -> method.getName().equals(methodName))
                .map(method -> ruleOf(controller, method))
                .findFirst()
                .orElse(null);
    }

    @Test
    void hardDeleteEndpoints_whenAnyExists_thenAllOfThemRequireAnAdministratorOrTheOwner() throws Exception {
        List<String> unprotected = new ArrayList<>();
        int hardDeleteEndpoints = 0;

        for (Class<?> controller : allControllers()) {
            for (Method method : controller.getDeclaredMethods()) {
                if (isHardDelete(method)) {
                    hardDeleteEndpoints++;
                    PreAuthorize rule = ruleOf(controller, method);
                    if (rule == null) {
                        unprotected.add(controller.getSimpleName() + "#" + method.getName());
                    }
                }
            }
        }

        assertThat(hardDeleteEndpoints).as("hard delete endpoints found").isGreaterThan(10);
        assertThat(unprotected).as("a physical delete reachable by any signed-in account").isEmpty();
    }

    @Test
    void matchDetails_whenAnyOfItsEndpointsIsCalled_thenOnlyAnAdministratorPasses() {
        PreAuthorize rule = AnnotatedElementUtils.findMergedAnnotation(MatchDetailsController.class, PreAuthorize.class);

        assertThat(rule).isNotNull();
        assertThat(rule.value()).isEqualTo(AccessRules.ADMIN_ONLY);
    }

    @Test
    void wholeMenuAndItsAssignments_whenRead_thenOnlyThePlatformOwnerPasses() {
        for (Class<?> controller : List.of(MenuController.class, RolesMenuController.class)) {
            for (String reader : List.of("getAll", "getById")) {
                PreAuthorize rule = ruleOfMethodNamed(controller, reader);
                assertThat(rule).as(controller.getSimpleName() + "#" + reader).isNotNull();
                assertThat(rule.value()).isEqualTo(AccessRules.PLATFORM_OWNER_ONLY);
            }
        }
    }

    @Test
    void roleAssignmentsOfAccounts_whenRead_thenOnlyAnAdministratorPasses() {
        for (String reader : List.of("getAll", "getById", "getByUserId")) {
            PreAuthorize rule = ruleOfMethodNamed(UsersRolesController.class, reader);
            assertThat(rule).as("UsersRolesController#" + reader).isNotNull();
            assertThat(rule.value()).isEqualTo(AccessRules.ADMIN_ONLY);
        }
    }
}
