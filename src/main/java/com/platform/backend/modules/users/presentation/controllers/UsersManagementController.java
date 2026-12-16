package com.platform.backend.modules.users.presentation.controllers;

import com.platform.backend.modules.users.application.iservices.IUsersManagementService;
import com.platform.backend.modules.users.domain.enums.UserSection;
import com.platform.backend.modules.users.domain.exception.UserListError;
import com.platform.backend.modules.users.domain.filters.UserOrganizationFilter;
import com.platform.backend.modules.users.presentation.requests.CreateUserRequest.CreateUserRequest;
import com.platform.backend.modules.users.presentation.requests.UpdateUserRequest.UpdateUserRequest;
import com.platform.backend.modules.users.presentation.responses.UserCountsResponse.UserCountsResponse;
import com.platform.backend.modules.users.presentation.responses.UserListItemResponse.UserListItemResponse;
import com.platform.backend.modules.users.presentation.responses.UserOrganizationCountResponse.UserOrganizationCountResponse;
import com.platform.backend.modules.users.presentation.responses.UserResponse.UserResponse;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import com.platform.backend.shared.infraestructure.pagination.ListQueryResolver;
import com.platform.backend.shared.infraestructure.security.AccessRules;
import com.platform.backend.shared.presentation.requests.ListRequest.ListRequest;
import com.platform.backend.shared.presentation.responses.ApiResponse;
import com.platform.backend.shared.presentation.responses.PageResponse.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Users", description = "User management")
@RestController
@RequestMapping("/users")
public class UsersManagementController {

    private static final String ORGANIZATION_FIELD = "organization";
    /** What {@code organization} says to read only the accounts that belong to no organization, that is, to the platform owner. */
    private static final String PLATFORM = "PLATFORM";

    private final IUsersManagementService usersManagementService;
    private final ListQueryResolver listQueryResolver;

    public UsersManagementController(IUsersManagementService usersManagementService, ListQueryResolver listQueryResolver) {
        this.usersManagementService = usersManagementService;
        this.listQueryResolver = listQueryResolver;
    }

    /**
     * The accounts of each list can be narrowed with {@code organization}: an organization's id, or {@code PLATFORM} for
     * the accounts that belong to none. An administrator of an organization only ever sees their own, whatever they ask.
     */
    @GetMapping
    @PreAuthorize(AccessRules.ADMIN_ONLY)
    public ResponseEntity<ApiResponse<PageResponse<UserListItemResponse>>> getAllUsers(
            ListRequest request, @RequestParam(required = false) String organization) {
        return listUsers(UserSection.ALL, request, organization);
    }

    /** Accounts of the platform owner: only the owner sees them (an organization's administrator has none of these). */
    @GetMapping("/owners")
    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    public ResponseEntity<ApiResponse<PageResponse<UserListItemResponse>>> getOwnerUsers(
            ListRequest request, @RequestParam(required = false) String organization) {
        return listUsers(UserSection.OWNERS, request, organization);
    }

    @GetMapping("/admins")
    @PreAuthorize(AccessRules.ADMIN_ONLY)
    public ResponseEntity<ApiResponse<PageResponse<UserListItemResponse>>> getAdminUsers(
            ListRequest request, @RequestParam(required = false) String organization) {
        return listUsers(UserSection.ADMINS, request, organization);
    }

    @GetMapping("/regular")
    @PreAuthorize(AccessRules.ADMIN_ONLY)
    public ResponseEntity<ApiResponse<PageResponse<UserListItemResponse>>> getRegularUsers(
            ListRequest request, @RequestParam(required = false) String organization) {
        return listUsers(UserSection.APP_USERS, request, organization);
    }

    /** How many administrators each organization has (for the same search): one card per organization on the owner's screen. */
    @GetMapping("/admins/organization-counts")
    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    public ResponseEntity<ApiResponse<List<UserOrganizationCountResponse>>> countAdminUsersByOrganization(ListRequest request) {
        return countByOrganization(UserSection.ADMINS, request);
    }

    /** The same for the users of the app. */
    @GetMapping("/regular/organization-counts")
    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    public ResponseEntity<ApiResponse<List<UserOrganizationCountResponse>>> countRegularUsersByOrganization(ListRequest request) {
        return countByOrganization(UserSection.APP_USERS, request);
    }

    /** The number on each tab of the users screen; only {@code search} is read from the request. */
    @GetMapping("/counts")
    @PreAuthorize(AccessRules.ADMIN_ONLY)
    public ResponseEntity<ApiResponse<UserCountsResponse>> countUsersBySection(ListRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(
                usersManagementService.countUsersBySection(listQueryResolver.searchTerms(request.getSearch()))));
    }

    @GetMapping("/{id}")
    @PreAuthorize(AccessRules.ADMIN_ONLY)
    public ResponseEntity<ApiResponse<UserResponse>> getUserById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(usersManagementService.getUserById(id)));
    }

    // Accounts are managed only by administrators; a user of the app has no business reading or creating them.
    @PostMapping
    @PreAuthorize(AccessRules.ADMIN_ONLY)
    public ResponseEntity<ApiResponse<UserResponse>> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(usersManagementService.createUser(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize(AccessRules.ADMIN_ONLY)
    public ResponseEntity<ApiResponse<UserResponse>> updateUser(@PathVariable UUID id,
                                                                 @Valid @RequestBody UpdateUserRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(usersManagementService.updateUser(id, request)));
    }

    /** Erases the account from the database: there is no way back, so only an administrator can. */
    @DeleteMapping("/{id}")
    @PreAuthorize(AccessRules.ADMIN_ONLY)
    public ResponseEntity<ApiResponse<Void>> hardDelete(@PathVariable UUID id) {
        usersManagementService.hardDelete(id);
        return ResponseEntity.ok(ApiResponse.deleted());
    }

    private ResponseEntity<ApiResponse<PageResponse<UserListItemResponse>>> listUsers(
            UserSection section, ListRequest request, String organization) {
        return ResponseEntity.ok(ApiResponse.ok(usersManagementService.getUsers(
                section,
                listQueryResolver.pageQuery(request.getPage(), request.getSize()),
                listQueryResolver.searchTerms(request.getSearch()),
                parseOrganization(organization))));
    }

    private ResponseEntity<ApiResponse<List<UserOrganizationCountResponse>>> countByOrganization(
            UserSection section, ListRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(usersManagementService.countUsersByOrganization(
                section, listQueryResolver.searchTerms(request.getSearch()))));
    }

    /** Nothing asked is no narrowing; anything that is not an organization's id nor {@code PLATFORM} is a 400. */
    private static UserOrganizationFilter parseOrganization(String value) {
        if (!StringUtils.hasText(value)) {
            return UserOrganizationFilter.ANY;
        }
        String trimmed = value.trim();
        if (PLATFORM.equalsIgnoreCase(trimmed)) {
            return UserOrganizationFilter.PLATFORM;
        }
        try {
            return UserOrganizationFilter.of(UUID.fromString(trimmed));
        } catch (IllegalArgumentException invalid) {
            throw new FieldValidationException(ORGANIZATION_FIELD, UserListError.INVALID_ORGANIZATION.name());
        }
    }
}
