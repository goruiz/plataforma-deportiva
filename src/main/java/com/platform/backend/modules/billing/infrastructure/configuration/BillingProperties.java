package com.platform.backend.modules.billing.infrastructure.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Billing settings from {@code app.billing.*}. What a plan costs and allows is not here: the platform owner edits it in
 * the database (see {@code billing_plans}); the price and limits in the properties file only seed that table.
 *
 * @param paymentInstructions how an organizer pays the platform owner by hand (bank account, contact...); shown as it is
 *                            in «Mi plan». Blank when nothing was configured.
 */
@ConfigurationProperties(prefix = "app.billing")
public record BillingProperties(int trialMonths, int graceDays, String paymentInstructions) {}
