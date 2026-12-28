package com.platform.backend.modules.users.application.services;

import com.platform.backend.modules.users.domain.entities.UsersEntity;
import com.platform.backend.modules.users.domain.entities.UsersRolesEntity;
import com.platform.backend.modules.users.domain.irepositories.IRoleRepository;
import com.platform.backend.modules.users.domain.irepositories.IUsersRolesRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.UUID;

/**
 * Every account starts as a plain app user ("Usuario", app.security.mobile-user-role-id, seeded by V13 with the app's
 * menu), whoever creates it: the menu is granted by role and an account with none sees it empty. Being an administrator
 * or a team manager is added to it later.
 */
@Component
@RequiredArgsConstructor
public class AppUserRoleAssigner {

    private static final Logger LOGGER = LoggerFactory.getLogger(AppUserRoleAssigner.class);

    private final IRoleRepository roleRepository;
    private final IUsersRolesRepository usersRolesRepository;

    @Value("${app.security.mobile-user-role-id:}")
    private String mobileUserRoleId;

    public void assignTo(UsersEntity user) {
        if (!StringUtils.hasText(mobileUserRoleId)) {
            return;
        }
        UUID roleId = UUID.fromString(mobileUserRoleId);
        roleRepository.findActiveById(roleId).ifPresentOrElse(role -> {
            UsersRolesEntity assignment = new UsersRolesEntity();
            assignment.setUser(user);
            assignment.setRole(role);
            usersRolesRepository.save(assignment);
        }, () -> LOGGER.warn("The mobile user role {} does not exist: account {} is left without a role", roleId, user.getId()));
    }
}
