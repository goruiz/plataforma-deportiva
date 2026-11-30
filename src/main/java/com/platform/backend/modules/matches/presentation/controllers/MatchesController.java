package com.platform.backend.modules.matches.presentation.controllers;

import com.platform.backend.modules.matches.application.iservices.IMatchesService;
import com.platform.backend.modules.matches.presentation.requests.CreateMatchRequest.CreateMatchRequest;
import com.platform.backend.modules.matches.presentation.requests.RescheduleDateRequest.RescheduleDateRequest;
import com.platform.backend.modules.matches.presentation.requests.RescheduleMatchRequest.RescheduleMatchRequest;
import com.platform.backend.modules.matches.presentation.requests.UpdateMatchRequest.UpdateMatchRequest;
import com.platform.backend.modules.matches.presentation.responses.MatchResponse.MatchResponse;
import com.platform.backend.shared.infraestructure.security.AccessRules;
import com.platform.backend.shared.presentation.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Tag(name = "Matches", description = "Match management")
@RestController
@RequestMapping("/matches")
@RequiredArgsConstructor
public class MatchesController {

    private final IMatchesService matchesService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<MatchResponse>>> getAll() {
        return ResponseEntity.ok(ApiResponse.ok(matchesService.getAll()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<MatchResponse>> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(matchesService.getById(id)));
    }

    @GetMapping("/mine")
    public ResponseEntity<ApiResponse<List<MatchResponse>>> getMine() {
        return ResponseEntity.ok(ApiResponse.ok(matchesService.getMine()));
    }

    @GetMapping("/by-event/{eventId}")
    public ResponseEntity<ApiResponse<List<MatchResponse>>> getByEventId(@PathVariable UUID eventId) {
        return ResponseEntity.ok(ApiResponse.ok(matchesService.getByEventId(eventId)));
    }

    /** The matches of a court; with {@code from} (yyyy-MM-ddTHH:mm:ss) only those that kick off from then on. */
    @GetMapping("/by-court/{courtId}")
    public ResponseEntity<ApiResponse<List<MatchResponse>>> getByCourtId(
            @PathVariable UUID courtId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from) {
        return ResponseEntity.ok(ApiResponse.ok(matchesService.getByCourtId(courtId, from)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<MatchResponse>> create(@Valid @RequestBody CreateMatchRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.created(matchesService.create(request)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<MatchResponse>> update(@PathVariable UUID id,
                                                             @Valid @RequestBody UpdateMatchRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(matchesService.update(id, request)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID id) {
        matchesService.delete(id);
        return ResponseEntity.ok(ApiResponse.deleted());
    }

    @PatchMapping("/by-event/{eventId}/reschedule-date")
    public ResponseEntity<ApiResponse<List<MatchResponse>>> rescheduleDate(
            @PathVariable UUID eventId,
            @Valid @RequestBody RescheduleDateRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(matchesService.rescheduleDate(eventId, request)));
    }

    @PatchMapping("/{id}/postpone")
    public ResponseEntity<ApiResponse<MatchResponse>> postpone(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(matchesService.postpone(id)));
    }

    @PatchMapping("/{id}/suspend")
    public ResponseEntity<ApiResponse<MatchResponse>> suspend(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(matchesService.suspend(id)));
    }

    /** Confirms the recorded result as official (an informative stamp: it does not change the standings). */
    @PatchMapping("/{id}/validate-result")
    public ResponseEntity<ApiResponse<MatchResponse>> validateResult(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(matchesService.validateResult(id)));
    }

    @PatchMapping("/{id}/reschedule")
    public ResponseEntity<ApiResponse<MatchResponse>> reschedule(
            @PathVariable UUID id,
            @Valid @RequestBody RescheduleMatchRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(matchesService.rescheduleMatch(id, request)));
    }

    @PreAuthorize(AccessRules.ADMIN_ONLY)
    @DeleteMapping("/{id}/hard")
    public ResponseEntity<ApiResponse<Void>> hardDelete(@PathVariable UUID id) {
        matchesService.hardDelete(id);
        return ResponseEntity.ok(ApiResponse.deleted());
    }
}
