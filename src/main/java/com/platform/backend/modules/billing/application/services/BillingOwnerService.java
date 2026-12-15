package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IBillingOwnerService;
import com.platform.backend.modules.billing.domain.entities.OrganizationSubscriptionEntity;
import com.platform.backend.modules.billing.domain.enums.AccessOverride;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.irepositories.IPaymentRepository;
import com.platform.backend.modules.billing.domain.irepositories.ISubscriptionRepository;
import com.platform.backend.modules.billing.domain.models.SubscriptionAccess;
import com.platform.backend.modules.billing.presentation.requests.AdjustCoverageRequest.AdjustCoverageRequest;
import com.platform.backend.modules.billing.presentation.requests.SetAccessOverrideRequest.SetAccessOverrideRequest;
import com.platform.backend.modules.billing.presentation.responses.OrganizationSubscriptionResponse.OrganizationSubscriptionResponse;
import com.platform.backend.modules.billing.presentation.responses.PaymentResponse.PaymentResponse;
import com.platform.backend.modules.organizations.domain.entities.OrganizationsEntity;
import com.platform.backend.modules.organizations.domain.irepositories.IOrganizationRepository;
import com.platform.backend.shared.domain.pagination.PageQuery;
import com.platform.backend.shared.domain.pagination.PageResult;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BillingOwnerService implements IBillingOwnerService {

    private static final Logger log = LoggerFactory.getLogger(BillingOwnerService.class);

    private static final String MODE_FIELD = "mode";
    private static final String NOTE_FIELD = "note";
    private static final String DAYS_FIELD = "days";
    /** The most days one manual adjustment may move, a year either way, so a typo cannot hand out decades. */
    private static final int MAX_ADJUSTMENT_DAYS = 365;

    private final ISubscriptionRepository subscriptionRepository;
    private final IPaymentRepository paymentRepository;
    private final IOrganizationRepository organizationRepository;
    private final SubscriptionService subscriptionService;
    private final SubscriptionAccessCalculator accessCalculator;
    private final PaymentResponseMapper paymentResponseMapper;

    @Transactional
    @Override
    public List<OrganizationSubscriptionResponse> listSubscriptions() {
        Map<UUID, LocalDateTime> lastPaidAt = paymentRepository.lastPaidAtByOrganization();
        LocalDateTime now = now();
        return organizationRepository.findAllActive().stream()
                .map(organization -> toResponse(organization, subscriptionService.findOrCreate(organization.getId()),
                        lastPaidAt.get(organization.getId()), now))
                .sorted(Comparator.comparing(OrganizationSubscriptionResponse::organizationName,
                        String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Transactional(readOnly = true)
    @Override
    public PageResult<PaymentResponse> listPayments(UUID organizationId, PaymentStatus status, PageQuery pageQuery) {
        Map<UUID, String> names = organizationNames();
        return paymentRepository.search(organizationId, status, pageQuery)
                .map(payment -> paymentResponseMapper.toResponse(payment, names.get(payment.getOrganizationId())));
    }

    @Transactional
    @Override
    public OrganizationSubscriptionResponse setAccessOverride(UUID organizationId, SetAccessOverrideRequest request) {
        AccessOverride mode = parseMode(request.mode());
        String note = request.note() == null ? null : request.note().trim();
        if (mode != AccessOverride.NONE && !StringUtils.hasText(note)) {
            throw new FieldValidationException(NOTE_FIELD, BillingError.NOTE_REQUIRED.name());
        }
        OrganizationSubscriptionEntity subscription = lockedSubscriptionOf(organizationId);
        subscription.setAccessOverride(mode);
        subscription.setOverrideNote(mode == AccessOverride.NONE ? null : note);
        log.info("Plan of organization {} set to {} by hand", organizationId, mode);
        return save(organizationId, subscription);
    }

    @Transactional
    @Override
    public OrganizationSubscriptionResponse adjustCoverage(UUID organizationId, AdjustCoverageRequest request) {
        int days = request.days();
        if (days == 0 || Math.abs(days) > MAX_ADJUSTMENT_DAYS) {
            throw new FieldValidationException(DAYS_FIELD, BillingError.DAYS_OUT_OF_RANGE.name());
        }
        OrganizationSubscriptionEntity subscription = lockedSubscriptionOf(organizationId);
        LocalDateTime now = now();
        // Days given count from today when what was covered already ran out; days taken away count from the covered date.
        LocalDateTime base = days > 0
                ? SubscriptionAccess.renewalStart(subscription.getTrialEndsAt(), subscription.getPaidUntil(), now)
                : accessCalculator.evaluate(subscription, now).coveredUntil();
        LocalDateTime target = base.plusDays(days);
        subscription.setPaidUntil(target);
        if (target.isBefore(subscription.getTrialEndsAt())) {
            subscription.setTrialEndsAt(target);
        }
        subscription.setOverrideNote(request.note().trim());
        log.info("Coverage of organization {} moved by {} days by hand", organizationId, days);
        return save(organizationId, subscription);
    }

    private OrganizationSubscriptionEntity lockedSubscriptionOf(UUID organizationId) {
        requireOrganization(organizationId);
        subscriptionService.findOrCreate(organizationId);
        return subscriptionRepository.lockByOrganizationId(organizationId).orElseThrow();
    }

    private OrganizationSubscriptionResponse save(UUID organizationId, OrganizationSubscriptionEntity subscription) {
        OrganizationSubscriptionEntity saved = subscriptionRepository.save(subscription);
        OrganizationsEntity organization = requireOrganization(organizationId);
        LocalDateTime lastPaidAt = paymentRepository.lastPaidAtByOrganization().get(organizationId);
        return toResponse(organization, saved, lastPaidAt, now());
    }

    private OrganizationSubscriptionResponse toResponse(OrganizationsEntity organization,
                                                        OrganizationSubscriptionEntity subscription,
                                                        LocalDateTime lastPaidAt, LocalDateTime now) {
        SubscriptionAccess access = accessCalculator.evaluate(subscription, now);
        return new OrganizationSubscriptionResponse(organization.getId(), organization.getName(), access.plan(),
                access.state(), subscription.getTrialEndsAt(), subscription.getPaidUntil(), access.coveredUntil(),
                access.graceEndsAt(), subscription.getAccessOverride(), subscription.getOverrideNote(), lastPaidAt);
    }

    private OrganizationsEntity requireOrganization(UUID organizationId) {
        return organizationRepository.findActiveById(organizationId)
                .orElseThrow(() -> new EntityNotFoundException("Organization not found with id: " + organizationId));
    }

    private Map<UUID, String> organizationNames() {
        Map<UUID, String> names = new HashMap<>();
        organizationRepository.findAllActive().forEach(organization -> names.put(organization.getId(), organization.getName()));
        return names;
    }

    private AccessOverride parseMode(String mode) {
        try {
            return AccessOverride.valueOf(mode);
        } catch (IllegalArgumentException invalidMode) {
            throw new FieldValidationException(MODE_FIELD, BillingError.INVALID_OVERRIDE.name());
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    }
}
