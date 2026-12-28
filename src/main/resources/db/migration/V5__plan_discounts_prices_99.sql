-- Longer terms are now defined by a discount over the plan's monthly price: the price is calculated from it and ends in .99.

-- IF NOT EXISTS: a database the tests ran against may already have it (they let Hibernate update the schema).
ALTER TABLE billing_plan_term_prices ADD COLUMN IF NOT EXISTS discount_percent integer;

-- Round monthly prices move one cent down (8.00 -> 7.99); any other value the owner wrote stays.
UPDATE billing_plans SET price_cents = price_cents - 1
WHERE deleted_at IS NULL AND price_cents > 0 AND price_cents % 100 = 0;

UPDATE billing_plan_term_prices
SET discount_percent = CASE term WHEN 'QUARTERLY' THEN 10 WHEN 'SEMIANNUAL' THEN 15 ELSE 20 END;

-- The discounted price lowered to the closest amount ending in .99 (integer division), as TermPrice does.
UPDATE billing_plan_term_prices term_price
SET price_cents = (
    SELECT CASE WHEN discounted.cents < 99 THEN discounted.cents ELSE (discounted.cents + 1) / 100 * 100 - 1 END
    FROM (SELECT plan.price_cents
                 * CASE term_price.term WHEN 'QUARTERLY' THEN 3 WHEN 'SEMIANNUAL' THEN 6 ELSE 12 END
                 * (100 - term_price.discount_percent) / 100 AS cents
          FROM billing_plans plan WHERE plan.id = term_price.plan_id) AS discounted
);

ALTER TABLE billing_plan_term_prices ALTER COLUMN discount_percent SET NOT NULL;
