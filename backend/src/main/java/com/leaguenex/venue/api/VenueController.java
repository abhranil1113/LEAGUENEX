package com.leaguenex.venue.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.venue.application.VenueService;
import com.leaguenex.venue.dto.VenueDtos.AvailabilityRequest;
import com.leaguenex.venue.dto.VenueDtos.AvailabilityResponse;
import com.leaguenex.venue.dto.VenueDtos.StatusRequest;
import com.leaguenex.venue.dto.VenueDtos.VenueRequest;
import com.leaguenex.venue.dto.VenueDtos.VenueResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/venues")
@Tag(name = "Venues", description = "Venue management, availability/blackout periods, and venue schedule")
public class VenueController {

    private final VenueService venueService;

    public VenueController(VenueService venueService) {
        this.venueService = venueService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List venues", description = "Paginated, scoped list of venues filtered by organization, status, country, and city")
    public ApiResponse<PageResponse<VenueResponse>> list(
            Authentication auth,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String countryCode,
            @RequestParam(required = false) String city,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(venueService.list(auth, organizationId, status, countryCode, city, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Create venue", description = "Creates a new venue with optional organization ownership")
    public ApiResponse<VenueResponse> create(Authentication auth, @Valid @RequestBody VenueRequest req) {
        return ApiResponse.ok("Venue created", venueService.create(auth, req));
    }

    @GetMapping("/{venueId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get venue details", description = "Retrieves a venue if the user has scoped access")
    public ApiResponse<VenueResponse> get(Authentication auth, @PathVariable UUID venueId) {
        return ApiResponse.ok(venueService.get(auth, venueId));
    }

    @PutMapping("/{venueId}")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Update venue", description = "Updates venue metadata, location, and capacity")
    public ApiResponse<VenueResponse> update(
            Authentication auth,
            @PathVariable UUID venueId,
            @Valid @RequestBody VenueRequest req
    ) {
        return ApiResponse.ok(venueService.update(auth, venueId, req));
    }

    @PatchMapping("/{venueId}/status")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Update venue status", description = "Updates venue operational status (ACTIVE, MAINTENANCE, INACTIVE)")
    public ApiResponse<VenueResponse> updateStatus(
            Authentication auth,
            @PathVariable UUID venueId,
            @Valid @RequestBody StatusRequest req
    ) {
        return ApiResponse.ok(venueService.updateStatus(auth, venueId, req.status()));
    }

    @GetMapping("/{venueId}/availability")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List venue availability", description = "Lists availability, blackout, and maintenance periods for a venue")
    public ApiResponse<List<AvailabilityResponse>> listAvailability(
            Authentication auth,
            @PathVariable UUID venueId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        return ApiResponse.ok(venueService.listAvailability(auth, venueId, from, to));
    }

    @PostMapping("/{venueId}/availability")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Create venue availability window", description = "Creates an availability, blackout, or maintenance period without overlapping existing slots or fixtures")
    public ApiResponse<AvailabilityResponse> createAvailability(
            Authentication auth,
            @PathVariable UUID venueId,
            @Valid @RequestBody AvailabilityRequest req
    ) {
        return ApiResponse.ok(venueService.createAvailability(auth, venueId, req));
    }

    @PutMapping("/{venueId}/availability/{availabilityId}")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Update venue availability window", description = "Updates an existing availability or blackout period")
    public ApiResponse<AvailabilityResponse> updateAvailability(
            Authentication auth,
            @PathVariable UUID venueId,
            @PathVariable UUID availabilityId,
            @Valid @RequestBody AvailabilityRequest req
    ) {
        return ApiResponse.ok(venueService.updateAvailability(auth, venueId, availabilityId, req));
    }

    @DeleteMapping("/{venueId}/availability/{availabilityId}")
    @PreAuthorize("hasAuthority('FIXTURE_MANAGE')")
    @Operation(summary = "Delete venue availability window", description = "Removes a venue availability or blackout period")
    public ApiResponse<Void> deleteAvailability(
            Authentication auth,
            @PathVariable UUID venueId,
            @PathVariable UUID availabilityId
    ) {
        venueService.deleteAvailability(auth, venueId, availabilityId);
        return ApiResponse.okMessage("Availability window deleted");
    }

    @GetMapping("/{venueId}/schedule")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get venue schedule", description = "Lists scheduled, confirmed, and in-progress fixtures assigned to this venue")
    public ApiResponse<List<Map<String, Object>>> getSchedule(Authentication auth, @PathVariable UUID venueId) {
        return ApiResponse.ok(venueService.getSchedule(auth, venueId));
    }
}
