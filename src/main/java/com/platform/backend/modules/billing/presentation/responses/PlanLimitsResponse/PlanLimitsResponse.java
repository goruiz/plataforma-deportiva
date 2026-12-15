package com.platform.backend.modules.billing.presentation.responses.PlanLimitsResponse;

/** What a plan allows; a null limit means there is none. */
public record PlanLimitsResponse(Integer maxActiveEvents, Integer maxTeamsPerEvent) {}
