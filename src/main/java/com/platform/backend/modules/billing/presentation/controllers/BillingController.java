package com.platform.backend.modules.billing.presentation.controllers;

import com.platform.backend.modules.billing.application.iservices.IBillingOwnerService;
import com.platform.backend.modules.billing.application.iservices.IBillingPaymentsService;
import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.application.iservices.ISubscriptionService;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.presentation.requests.UpdatePlanRequest.UpdatePlanRequest;
import com.platform.backend.modules.billing.presentation.responses.PlanOfferResponse.PlanOfferResponse;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.presentation.requests.AdjustCoverageRequest.AdjustCoverageRequest;
import com.platform.backend.modules.billing.presentation.requests.ConfirmPaymentRequest.ConfirmPaymentRequest;
import com.platform.backend.modules.billing.presentation.requests.SetAccessOverrideRequest.SetAccessOverrideRequest;
import com.platform.backend.modules.billing.presentation.responses.CheckoutResponse.CheckoutResponse;
import com.platform.backend.modules.billing.presentation.responses.MySubscriptionResponse.MySubscriptionResponse;
import com.platform.backend.modules.billing.presentation.responses.OrganizationSubscriptionResponse.OrganizationSubscriptionResponse;
import com.platform.backend.modules.billing.presentation.responses.PaymentResponse.PaymentResponse;
import com.platform.backend.modules.billing.presentation.responses.PlansCatalogResponse.PlansCatalogResponse;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import com.platform.backend.shared.infraestructure.pagination.ListQueryResolver;
import com.platform.backend.shared.infraestructure.security.AccessRules;
import com.platform.backend.shared.presentation.requests.ListRequest.ListRequest;
import com.platform.backend.shared.presentation.responses.ApiResponse;
import com.platform.backend.shared.presentation.responses.PageResponse.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Tag(name = "Billing", description = "Plans (Free or Pro) and the payments that move an organization to Pro")
@RestController
@RequestMapping("/billing")
@RequiredArgsConstructor
public class BillingController {

    private static final String STATUS_FIELD = "status";
    private static final String TIER_FIELD = "tier";

    private final ISubscriptionService subscriptionService;
    private final IPlanCatalogService planCatalogService;
    private final IBillingPaymentsService paymentsService;
    private final IBillingOwnerService ownerService;
    private final ListQueryResolver listQueryResolver;

    // ---- The organizer: their own plan and payments ----

    @PreAuthorize(AccessRules.ADMIN_ONLY)
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<MySubscriptionResponse>> getMine() {
        return ResponseEntity.ok(ApiResponse.ok(subscriptionService.getMine()));
    }

    /** What each plan includes and costs, for the «plans» section of the panel (the numbers are configuration, not text). */
    @PreAuthorize(AccessRules.ADMIN_ONLY)
    @GetMapping("/plans")
    public ResponseEntity<ApiResponse<PlansCatalogResponse>> getPlans() {
        return ResponseEntity.ok(ApiResponse.ok(planCatalogService.getCatalog()));
    }

    @PreAuthorize(AccessRules.ADMIN_ONLY)
    @GetMapping("/me/payments")
    public ResponseEntity<ApiResponse<PageResponse<PaymentResponse>>> getMyPayments(ListRequest request) {
        PageQuery pageQuery = listQueryResolver.pageQuery(request.getPage(), request.getSize());
        return ResponseEntity.ok(ApiResponse.ok(PageResponse.from(paymentsService.listMine(pageQuery))));
    }

    /** Starts the payment of one Pro period; the client opens the returned address in the browser. */
    @PreAuthorize(AccessRules.ADMIN_ONLY)
    @PostMapping("/checkout")
    public ResponseEntity<ApiResponse<CheckoutResponse>> startCheckout() {
        return ResponseEntity.ok(ApiResponse.ok(paymentsService.startCheckout()));
    }

    /** Called by the panel when the provider sends the buyer back; the provider, not the browser, says if it was paid. */
    @PreAuthorize(AccessRules.ADMIN_ONLY)
    @PostMapping("/confirm")
    public ResponseEntity<ApiResponse<PaymentResponse>> confirm(@Valid @RequestBody ConfirmPaymentRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(paymentsService.confirm(request)));
    }

    // ---- The platform owner: every organization ----

    /** Changes what a plan shows, costs and limits. */
    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @PutMapping("/plans/{tier}")
    public ResponseEntity<ApiResponse<PlanOfferResponse>> updatePlan(@PathVariable String tier,
                                                                    @Valid @RequestBody UpdatePlanRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(planCatalogService.update(parseTier(tier), request)));
    }

    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @GetMapping("/organizations")
    public ResponseEntity<ApiResponse<List<OrganizationSubscriptionResponse>>> listSubscriptions() {
        return ResponseEntity.ok(ApiResponse.ok(ownerService.listSubscriptions()));
    }

    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @GetMapping("/payments")
    public ResponseEntity<ApiResponse<PageResponse<PaymentResponse>>> listPayments(
            ListRequest request,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) String status) {
        PageQuery pageQuery = listQueryResolver.pageQuery(request.getPage(), request.getSize());
        return ResponseEntity.ok(ApiResponse.ok(PageResponse.from(
                ownerService.listPayments(organizationId, parseStatus(status), pageQuery))));
    }

    /** Forces Pro or Free on an organization, or goes back to what its dates say ({@code mode} NONE). */
    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @PutMapping("/organizations/{organizationId}/access-override")
    public ResponseEntity<ApiResponse<OrganizationSubscriptionResponse>> setAccessOverride(
            @PathVariable UUID organizationId, @Valid @RequestBody SetAccessOverrideRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(ownerService.setAccessOverride(organizationId, request)));
    }

    /** Gives or takes away days of coverage. */
    @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
    @PostMapping("/organizations/{organizationId}/coverage-adjustments")
    public ResponseEntity<ApiResponse<OrganizationSubscriptionResponse>> adjustCoverage(
            @PathVariable UUID organizationId, @Valid @RequestBody AdjustCoverageRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(ownerService.adjustCoverage(organizationId, request)));
    }

    private static PlanTier parseTier(String value) {
        try {
            return PlanTier.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new FieldValidationException(TIER_FIELD, BillingError.INVALID_PLAN.name());
        }
    }

    private static PaymentStatus parseStatus(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return PaymentStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new FieldValidationException(STATUS_FIELD, BillingError.INVALID_STATUS.name());
        }
    }
}
