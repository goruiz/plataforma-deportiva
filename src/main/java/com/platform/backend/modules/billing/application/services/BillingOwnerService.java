package com.platform.backend.modules.billing.application.services;

import com.platform.backend.modules.billing.application.iservices.IBillingOwnerService;
import com.platform.backend.modules.billing.application.iservices.IPlanCatalogService;
import com.platform.backend.modules.billing.domain.entities.OrganizationSubscriptionEntity;
import com.platform.backend.modules.billing.domain.entities.PaymentEntity;
import com.platform.backend.modules.billing.domain.enums.AccessOverride;
import com.platform.backend.modules.billing.domain.enums.ManualPaymentMethod;
import com.platform.backend.modules.billing.domain.enums.PaymentStatus;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.exception.BillingError;
import com.platform.backend.modules.billing.domain.irepositories.IPaymentRepository;
import com.platform.backend.modules.billing.domain.irepositories.ISubscriptionRepository;
import com.platform.backend.modules.billing.domain.models.SubscriptionAccess;
import com.platform.backend.modules.billing.presentation.requests.AdjustCoverageRequest.AdjustCoverageRequest;
import com.platform.backend.modules.billing.presentation.requests.RegisterManualPaymentRequest.RegisterManualPaymentRequest;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BillingOwnerService implements IBillingOwnerService {

    private static final Logger log = LoggerFactory.getLogger(BillingOwnerService.class);

    private static final String MODE_FIELD = "mode";
    private static final String NOTE_FIELD = "note";
    private static final String DAYS_FIELD = "days";
    private static final String METHOD_FIELD = "method";
    private static final String PLAN_FIELD = "plan";
    private static final String AMOUNT_FIELD = "amountCents";
    private static final String UNTIL_FIELD = "until";
    private static final String TEAM_LIMIT_FIELD = "teamLimit";
    /** The most teams one quoted plan may cover, so a typo cannot hand out millions. */
    private static final int MAX_CUSTOM_TEAM_LIMIT = 100_000;
    /** The most days one manual adjustment may move, a year either way, so a typo cannot hand out decades. */
    private static final int MAX_ADJUSTMENT_DAYS = 365;
    /** The most a payment registered by hand may be: the same limit a plan's price has, so a typo cannot slip in. */
    private static final int MAX_PAYMENT_CENTS = 1_000_000;
    /** How far ahead the last day of a paid plan may be, counted from today: two years, so an annual payment fits while a year is still covered. */
    private static final int MAX_UNTIL_DAYS_AHEAD = 732;

    private final ISubscriptionRepository subscriptionRepository;
    private final IPaymentRepository paymentRepository;
    private final IOrganizationRepository organizationRepository;
    private final IPlanCatalogService planCatalogService;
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

    /**
     * Activates a paid plan until a last day the platform owner chooses: the organizer paid by hand (transfer or cash) or it
     * is a courtesy. It is recorded as a payment already received (so it shows in the history and in «last payment»), sets
     * the plan that rules while the organization is covered and the date it is covered until; the plan goes back to Free by
     * itself the day after, and nothing is deleted. Changing the plan (an upgrade, say) may keep the same last day. Whatever was forced by hand is cleared, because the owner now decides the plan with this date.
     * <p>
     * This is the temporary manual flow: a payment gateway would create the same payment and move the same date itself.
     */
    @Transactional
    @Override
    public OrganizationSubscriptionResponse registerManualPayment(UUID organizationId,
                                                                  RegisterManualPaymentRequest request) {
        PlanTier plan = parsePaidPlan(request.plan());
        ManualPaymentMethod method = parseMethod(request.method());
        String note = StringUtils.hasText(request.note()) ? request.note().trim() : null;
        requireValidAmount(method, request.amountCents());
        Integer teamLimit = agreedTeamLimit(plan, request.teamLimit());
        if (method.isFree() && note == null) {
            throw new FieldValidationException(NOTE_FIELD, BillingError.NOTE_REQUIRED.name());
        }
        OrganizationSubscriptionEntity subscription = lockedSubscriptionOf(organizationId);
        LocalDateTime now = now();
        LocalDateTime periodStart = periodStartOf(subscription, now);
        // Pro lasts through the whole chosen day, so the plan ends when the next one begins.
        LocalDateTime coveredUntil = request.until().plusDays(1).atStartOfDay();
        boolean changesPlan = plan != accessCalculator.evaluate(subscription, now).plan()
                || !Objects.equals(teamLimit, subscription.getCustomTeamLimit());
        requireValidUntil(request.until(), coveredUntil, periodStart, now, changesPlan);

        paymentRepository.save(newManualPayment(organizationId, plan, method, request.amountCents(),
                daysPaid(periodStart, request.until()), note));
        subscription.setCoveredPlan(plan);
        subscription.setCustomTeamLimit(teamLimit);
        subscription.setPaidUntil(coveredUntil);
        if (coveredUntil.isBefore(subscription.getTrialEndsAt())) {
            subscription.setTrialEndsAt(coveredUntil);
        }
        subscription.setAccessOverride(AccessOverride.NONE);
        subscription.setOverrideNote(null);
        log.info("Plan {} activated for organization {} until {} ({}, {} cents)", plan, organizationId, request.until(), method,
                request.amountCents());
        return save(organizationId, subscription);
    }

    /** The teams a quoted plan was agreed for; any other plan has its own limit, so it keeps none. */
    private Integer agreedTeamLimit(PlanTier plan, Integer requested) {
        if (plan != PlanTier.CUSTOM) {
            return null;
        }
        if (requested == null || requested < 1 || requested > MAX_CUSTOM_TEAM_LIMIT) {
            throw new FieldValidationException(TEAM_LIMIT_FIELD, BillingError.TEAM_LIMIT_OUT_OF_RANGE.name());
        }
        return requested;
    }

    /**
     * Where the new period starts: the date already covered when nothing is forced (paying early never loses days) and
     * today when a plan was forced by hand, because then the covered date is not in effect.
     */
    private LocalDateTime periodStartOf(OrganizationSubscriptionEntity subscription, LocalDateTime now) {
        if (subscription.getAccessOverride() != AccessOverride.NONE) {
            return now;
        }
        return SubscriptionAccess.renewalStart(subscription.getTrialEndsAt(), subscription.getPaidUntil(), now);
    }

    private void requireValidAmount(ManualPaymentMethod method, int amountCents) {
        boolean valid = method.isFree() ? amountCents == 0 : amountCents >= 1 && amountCents <= MAX_PAYMENT_CENTS;
        if (!valid) {
            throw new FieldValidationException(AMOUNT_FIELD, BillingError.AMOUNT_OUT_OF_RANGE.name());
        }
    }

    /**
     * The last day must add days to what is covered (or, when the plan changes, at least keep them) and stay within two
     * years from today, so a typo cannot hand out decades.
     */
    private void requireValidUntil(LocalDate until, LocalDateTime coveredUntil, LocalDateTime periodStart,
                                   LocalDateTime now, boolean changesPlan) {
        boolean addsDays = changesPlan ? !coveredUntil.isBefore(periodStart) : coveredUntil.isAfter(periodStart);
        boolean withinTheHorizon = !until.isAfter(now.toLocalDate().plusDays(MAX_UNTIL_DAYS_AHEAD));
        if (!addsDays || !withinTheHorizon) {
            throw new FieldValidationException(UNTIL_FIELD, BillingError.UNTIL_OUT_OF_RANGE.name());
        }
    }

    /** The days a payment pays, for the history: calendar days from where the period starts to the chosen last day, at least one. */
    private int daysPaid(LocalDateTime periodStart, LocalDate until) {
        return (int) Math.max(1, ChronoUnit.DAYS.between(periodStart.toLocalDate(), until));
    }

    private PaymentEntity newManualPayment(UUID organizationId, PlanTier plan, ManualPaymentMethod method,
                                           int amountCents, int periodDays, String note) {
        PaymentEntity payment = new PaymentEntity();
        payment.setOrganizationId(organizationId);
        payment.setAmountCents(amountCents);
        payment.setCurrency(planCatalogService.paidPlan(plan).getCurrency());
        payment.setPlanTier(plan);
        payment.setPeriodDays(periodDays);
        payment.setStatus(PaymentStatus.PAID);
        payment.setProvider(method.providerType());
        // Every payment has a unique reference; a gateway would need it, a payment by hand just gets its own.
        payment.setClientTransactionId(UUID.randomUUID().toString());
        payment.setPaidAt(now());
        payment.setNote(note);
        return payment;
    }

    /** The plan bought must be one of the paid ones: Free is not bought. */
    private PlanTier parsePaidPlan(String plan) {
        try {
            PlanTier tier = PlanTier.valueOf(plan.trim().toUpperCase(Locale.ROOT));
            if (tier.isPaid()) {
                return tier;
            }
        } catch (IllegalArgumentException invalidPlan) {
            // falls through to the same refusal as the free plan
        }
        throw new FieldValidationException(PLAN_FIELD, BillingError.INVALID_PLAN.name());
    }

    private ManualPaymentMethod parseMethod(String method) {
        try {
            return ManualPaymentMethod.valueOf(method.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalidMethod) {
            throw new FieldValidationException(METHOD_FIELD, BillingError.INVALID_PAYMENT_METHOD.name());
        }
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
                access.graceEndsAt(), subscription.getAccessOverride(), subscription.getOverrideNote(), lastPaidAt,
                subscription.getCustomTeamLimit());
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
