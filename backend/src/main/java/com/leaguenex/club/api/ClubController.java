package com.leaguenex.club.api;

import com.leaguenex.club.application.ClubService;
import com.leaguenex.club.dto.ClubDtos.ClubMemberRequest;
import com.leaguenex.club.dto.ClubDtos.ClubMemberUpdateRequest;
import com.leaguenex.club.dto.ClubDtos.ClubResponse;
import com.leaguenex.club.dto.ClubDtos.ClubStatisticsResponse;
import com.leaguenex.club.dto.ClubDtos.CreateClubRequest;
import com.leaguenex.club.dto.ClubDtos.StatusRequest;
import com.leaguenex.club.dto.ClubDtos.UpdateClubRequest;
import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/clubs")
@Tag(name = "Clubs", description = "Club management, memberships, and club-level statistics")
public class ClubController {

    private final ClubService clubService;

    public ClubController(ClubService clubService) {
        this.clubService = clubService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "List clubs", description = "Paginated, scoped list of clubs filtered by organization, status, and country")
    public ApiResponse<PageResponse<ClubResponse>> list(
            Authentication auth,
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String countryCode,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(clubService.list(auth, organizationId, status, countryCode, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Create club", description = "Creates a new club within an organization and adds the creator as an active administrator")
    public ApiResponse<ClubResponse> create(Authentication auth, @Valid @RequestBody CreateClubRequest req) {
        return ApiResponse.ok("Club created", clubService.create(auth, req));
    }

    @GetMapping("/{clubId}")
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "Get club details", description = "Retrieves a club if the user has scoped access")
    public ApiResponse<ClubResponse> get(Authentication auth, @PathVariable UUID clubId) {
        return ApiResponse.ok(clubService.get(auth, clubId));
    }

    @PutMapping("/{clubId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Update club", description = "Updates club metadata and validates unique slug within organization")
    public ApiResponse<ClubResponse> update(
            Authentication auth,
            @PathVariable UUID clubId,
            @Valid @RequestBody UpdateClubRequest req
    ) {
        return ApiResponse.ok(clubService.update(auth, clubId, req));
    }

    @PatchMapping("/{clubId}/status")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Update club status", description = "Updates club status (ACTIVE, SUSPENDED, INACTIVE, ARCHIVED)")
    public ApiResponse<ClubResponse> updateStatus(
            Authentication auth,
            @PathVariable UUID clubId,
            @Valid @RequestBody StatusRequest req
    ) {
        return ApiResponse.ok(clubService.updateStatus(auth, clubId, req.status()));
    }

    @GetMapping("/{clubId}/members")
    @PreAuthorize("hasAuthority('CLUB_READ')")
    @Operation(summary = "List club members", description = "Lists users assigned to a club")
    public ApiResponse<List<Map<String, Object>>> listMembers(Authentication auth, @PathVariable UUID clubId) {
        return ApiResponse.ok(clubService.listMembers(auth, clubId));
    }

    @PostMapping("/{clubId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Add club member", description = "Adds a user to a club, preventing duplicate memberships")
    public ApiResponse<Map<String, Object>> addMember(
            Authentication auth,
            @PathVariable UUID clubId,
            @Valid @RequestBody ClubMemberRequest req
    ) {
        return ApiResponse.ok(clubService.addMember(auth, clubId, req));
    }

    @PatchMapping("/{clubId}/members/{userId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Update club member", description = "Updates a club member's type or status")
    public ApiResponse<Void> updateMember(
            Authentication auth,
            @PathVariable UUID clubId,
            @PathVariable UUID userId,
            @Valid @RequestBody ClubMemberUpdateRequest req
    ) {
        clubService.updateMember(auth, clubId, userId, req);
        return ApiResponse.okMessage("Club member updated");
    }

    @DeleteMapping("/{clubId}/members/{userId}")
    @PreAuthorize("hasAuthority('CLUB_WRITE')")
    @Operation(summary = "Remove club member", description = "Removes a user's membership from the club")
    public ApiResponse<Void> removeMember(
            Authentication auth,
            @PathVariable UUID clubId,
            @PathVariable UUID userId
    ) {
        clubService.removeMember(auth, clubId, userId);
        return ApiResponse.okMessage("Club member removed");
    }

    @GetMapping("/{clubId}/statistics")
    @PreAuthorize("hasAuthority('ANALYTICS_READ')")
    @Operation(summary = "Get club statistics", description = "Returns aggregate counts of teams, active teams, members, and active contracts")
    public ApiResponse<ClubStatisticsResponse> statistics(Authentication auth, @PathVariable UUID clubId) {
        return ApiResponse.ok(clubService.getStatistics(auth, clubId));
    }
}
