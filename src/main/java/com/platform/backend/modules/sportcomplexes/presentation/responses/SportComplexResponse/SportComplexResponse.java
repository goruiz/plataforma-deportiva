package com.platform.backend.modules.sportcomplexes.presentation.responses.SportComplexResponse;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
public class SportComplexResponse {

    private UUID id;
    private String name;
    private String description;
    private String location;
    private Double latitude;
    private Double longitude;
    /** The customer organization this complex belongs to; null for the platform owner's own. */
    private UUID organizationId;
    /** True when the organization's plan no longer covers the complex: it cannot be edited until the plan does. */
    private Boolean lockedByPlan = false;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
