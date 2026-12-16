package com.platform.backend.modules.teams.presentation.responses.TeamsEventsResponse;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
public class TeamsEventsResponse {

    private UUID id;
    private UUID teamId;
    private String teamName;
    private UUID eventId;
    private Integer groupNumber;
    private Integer seed;
    /** True when the team is beyond the teams per event the plan allows: its calendar cannot be generated while it is in. */
    private Boolean lockedByPlan = false;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
