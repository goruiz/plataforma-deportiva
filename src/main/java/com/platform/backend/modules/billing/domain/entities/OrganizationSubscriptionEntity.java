package com.platform.backend.modules.billing.domain.entities;

import com.platform.backend.modules.billing.domain.enums.AccessOverride;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.shared.domain.entities.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * The plan of one organization: when its trial ends, until when its payments cover it and what the platform owner
 * forced by hand, and which paid plan that cover is for. The plan in force is worked out from these (see
 * {@code SubscriptionAccess}), never stored.
 * <p>
 * It is deliberately not tenant-filtered: the platform owner reads every one, and an administrator only reaches the one
 * of their own organization through the service.
 */
@Entity
@Table(name = "organization_subscriptions")
public class OrganizationSubscriptionEntity extends BaseEntity {

    private static final int NOTE_MAX_LENGTH = 500;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "trial_ends_at", nullable = false)
    private LocalDateTime trialEndsAt;

    @Column(name = "paid_until")
    private LocalDateTime paidUntil;

    @Enumerated(EnumType.STRING)
    @Column(name = "access_override", length = 20, nullable = false)
    private AccessOverride accessOverride = AccessOverride.NONE;

    @Column(name = "override_note", length = NOTE_MAX_LENGTH)
    private String overrideNote;

    /** The paid plan that rules while the organization is covered: the trial's, then the one its last payment bought. */
    @Enumerated(EnumType.STRING)
    @Column(name = "covered_plan", length = 20, nullable = false)
    private PlanTier coveredPlan = PlanTier.PRO;

    /** The teams agreed for the quoted plan; null on any other plan. */
    @Column(name = "custom_team_limit")
    private Integer customTeamLimit;

    public OrganizationSubscriptionEntity() {}

    public Integer getCustomTeamLimit() { return customTeamLimit; }
    public void setCustomTeamLimit(Integer customTeamLimit) { this.customTeamLimit = customTeamLimit; }

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }

    public LocalDateTime getTrialEndsAt() { return trialEndsAt; }
    public void setTrialEndsAt(LocalDateTime trialEndsAt) { this.trialEndsAt = trialEndsAt; }

    public LocalDateTime getPaidUntil() { return paidUntil; }
    public void setPaidUntil(LocalDateTime paidUntil) { this.paidUntil = paidUntil; }

    public AccessOverride getAccessOverride() { return accessOverride; }
    public void setAccessOverride(AccessOverride accessOverride) { this.accessOverride = accessOverride; }

    public PlanTier getCoveredPlan() { return coveredPlan; }
    public void setCoveredPlan(PlanTier coveredPlan) { this.coveredPlan = coveredPlan; }

    public String getOverrideNote() { return overrideNote; }
    public void setOverrideNote(String overrideNote) { this.overrideNote = overrideNote; }
}
