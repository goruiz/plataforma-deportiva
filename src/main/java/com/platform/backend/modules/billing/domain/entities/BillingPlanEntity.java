package com.platform.backend.modules.billing.domain.entities;

import com.platform.backend.modules.billing.domain.enums.BillingTerm;
import com.platform.backend.modules.billing.domain.enums.PlanCapability;
import com.platform.backend.modules.billing.domain.enums.PlanFeature;
import com.platform.backend.modules.billing.domain.enums.PlanTier;
import com.platform.backend.modules.billing.domain.models.TermPrice;
import com.platform.backend.shared.domain.entities.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * One plan as the platform owner configured it: what is shown (name, description), what a paid period costs and which
 * limits apply and which capabilities it includes. A limit without a value is unlimited. Not tenant-filtered: every organization sees the same plans.
 */
@Entity
@Table(name = "billing_plans")
public class BillingPlanEntity extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "tier", length = 20, nullable = false)
    private PlanTier tier;

    @Column(name = "name", length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "price_cents", nullable = false)
    private int priceCents;

    @Column(name = "currency", length = 3, nullable = false)
    private String currency;

    @Column(name = "period_days", nullable = false)
    private int periodDays;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "billing_plan_limits", joinColumns = @JoinColumn(name = "plan_id"))
    @MapKeyColumn(name = "feature", length = 40)
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "limit_value", nullable = false)
    private Map<PlanFeature, Integer> limits = new EnumMap<>(PlanFeature.class);

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "billing_plan_capabilities", joinColumns = @JoinColumn(name = "plan_id"))
    @Column(name = "capability", length = 40, nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<PlanCapability> capabilities = EnumSet.noneOf(PlanCapability.class);

    /** The discount and resulting price of each longer term; a term without a row uses its default discount. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "billing_plan_term_prices", joinColumns = @JoinColumn(name = "plan_id"))
    @MapKeyColumn(name = "term", length = 20)
    @MapKeyEnumerated(EnumType.STRING)
    private Map<BillingTerm, TermPrice> termPrices = new EnumMap<>(BillingTerm.class);

    public BillingPlanEntity() {}

    public PlanTier getTier() { return tier; }
    public void setTier(PlanTier tier) { this.tier = tier; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public int getPriceCents() { return priceCents; }
    public void setPriceCents(int priceCents) { this.priceCents = priceCents; }

    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }

    public int getPeriodDays() { return periodDays; }
    public void setPeriodDays(int periodDays) { this.periodDays = periodDays; }

    public Map<PlanFeature, Integer> getLimits() { return limits; }
    public void setLimits(Map<PlanFeature, Integer> limits) { this.limits = limits; }

    public Map<BillingTerm, TermPrice> getTermPrices() { return termPrices; }
    public void setTermPrices(Map<BillingTerm, TermPrice> termPrices) { this.termPrices = termPrices; }

    /** What a term costs: what was saved for it or, when nothing was, the default discount of the term. */
    public TermPrice termPriceOf(BillingTerm term) {
        TermPrice saved = termPrices.get(term);
        return saved != null ? saved : TermPrice.discounted(priceCents, term.months(), term.defaultDiscountPercent());
    }

    public Set<PlanCapability> getCapabilities() { return capabilities; }
    public void setCapabilities(Set<PlanCapability> capabilities) { this.capabilities = capabilities; }
}
