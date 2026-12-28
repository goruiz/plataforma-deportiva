package com.platform.backend.modules.billing.domain.models;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * A longer term of a paid plan: the discount the owner gives over paying month by month, and the price that results, in
 * cents. The price is lowered to the closest amount ending in .99, so nobody pays more than the announced discount.
 */
@Embeddable
public record TermPrice(@Column(name = "discount_percent", nullable = false) int discountPercent,
                        @Column(name = "price_cents", nullable = false) int priceCents) {

    private static final int PRICE_ENDING_CENTS = 99;
    private static final int CENTS_PER_UNIT = 100;

    public static TermPrice discounted(int monthlyCents, int months, int discountPercent) {
        long discounted = (long) monthlyCents * months * (100 - discountPercent) / 100;
        return new TermPrice(discountPercent, (int) endInNinetyNine(discounted));
    }

    /** An amount under 0.99 has no lower price ending in .99, so it stays as it is. */
    private static long endInNinetyNine(long cents) {
        if (cents < PRICE_ENDING_CENTS) {
            return cents;
        }
        long nextCent = cents + 1;
        return nextCent - nextCent % CENTS_PER_UNIT - 1;
    }
}
