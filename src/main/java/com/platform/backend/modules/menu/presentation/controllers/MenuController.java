package com.platform.backend.modules.menu.presentation.controllers;

import com.platform.backend.shared.infraestructure.security.AccessRules;
import org.springframework.security.access.prepost.PreAuthorize;
import com.platform.backend.modules.menu.application.iservices.IMenuService;
import com.platform.backend.modules.menu.presentation.requests.CreateMenuRequest.CreateMenuRequest;
import com.platform.backend.modules.menu.presentation.requests.ReorderMenusRequest.ReorderMenusRequest;
import com.platform.backend.modules.menu.presentation.requests.UpdateMenuRequest.UpdateMenuRequest;
import com.platform.backend.modules.menu.presentation.responses.MenuResponse.MenuResponse;
import com.platform.backend.modules.menu.presentation.responses.MenuResponse.MenuTreeResponse;
import com.platform.backend.modules.users.infrastructure.configuration.security.AuthenticatedUser;
import com.platform.backend.shared.presentation.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@Tag(name = "Menu", description = "Navigation menu management")
@RestController
@RequestMapping("/menu")
@RequiredArgsConstructor
public class MenuController {

    private final IMenuService menuService;

    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @GetMapping
    public ResponseEntity<ApiResponse<List<MenuTreeResponse>>> getAll() {
        return ResponseEntity.ok(ApiResponse.ok(menuService.getAll()));
    }

    @GetMapping("/for-current-user")
    public ResponseEntity<ApiResponse<List<MenuTreeResponse>>> getForCurrentUser(
            @AuthenticationPrincipal AuthenticatedUser principal) {
        return ResponseEntity.ok(ApiResponse.ok(menuService.getForUser(principal.getId())));
    }

    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<MenuResponse>> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(menuService.getById(id)));
    }

    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @PostMapping
    public ResponseEntity<ApiResponse<MenuResponse>> create(@Valid @RequestBody CreateMenuRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(menuService.create(request)));
    }

    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @PutMapping("/reorder")
    public ResponseEntity<ApiResponse<List<MenuTreeResponse>>> reorder(@Valid @RequestBody ReorderMenusRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(menuService.reorder(request)));
    }

    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<MenuResponse>> update(@PathVariable UUID id,
                                                            @Valid @RequestBody UpdateMenuRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(menuService.update(id, request)));
    }

    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID id) {
        menuService.delete(id);
        return ResponseEntity.ok(ApiResponse.deleted());
    }

    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @DeleteMapping("/{id}/hard")
    public ResponseEntity<ApiResponse<Void>> hardDelete(@PathVariable UUID id) {
        menuService.hardDelete(id);
        return ResponseEntity.ok(ApiResponse.deleted());
    }
}
