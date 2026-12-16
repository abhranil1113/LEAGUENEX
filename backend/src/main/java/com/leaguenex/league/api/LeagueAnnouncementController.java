package com.leaguenex.league.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.league.application.LeagueAnnouncementService;
import com.leaguenex.league.dto.LeagueDtos.AnnouncementResponse;
import com.leaguenex.league.dto.LeagueDtos.CreateAnnouncementRequest;
import com.leaguenex.league.dto.LeagueDtos.UpdateAnnouncementRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/leagues/{leagueId}/announcements")
@Tag(name = "League Announcements", description = "Create, publish, update, and delete league announcements")
public class LeagueAnnouncementController {

    private final LeagueAnnouncementService announcementService;

    public LeagueAnnouncementController(LeagueAnnouncementService announcementService) {
        this.announcementService = announcementService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "List announcements", description = "Lists paginated announcements for a league")
    public ApiResponse<PageResponse<AnnouncementResponse>> list(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return ApiResponse.ok(announcementService.list(auth, leagueId, pageable));
    }

    @GetMapping("/{announcementId}")
    @PreAuthorize("hasAuthority('LEAGUE_READ')")
    @Operation(summary = "Get announcement", description = "Retrieves a single announcement belonging to the league")
    public ApiResponse<AnnouncementResponse> get(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID announcementId
    ) {
        return ApiResponse.ok(announcementService.get(auth, leagueId, announcementId));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Create announcement", description = "Creates a draft announcement for a league")
    public ApiResponse<AnnouncementResponse> create(
            Authentication auth,
            @PathVariable UUID leagueId,
            @Valid @RequestBody CreateAnnouncementRequest req
    ) {
        return ApiResponse.ok("Announcement created", announcementService.create(auth, leagueId, req));
    }

    @PutMapping("/{announcementId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Update announcement", description = "Updates title, body, priority, season, or expiration of an announcement")
    public ApiResponse<AnnouncementResponse> update(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID announcementId,
            @Valid @RequestBody UpdateAnnouncementRequest req
    ) {
        return ApiResponse.ok(announcementService.update(auth, leagueId, announcementId, req));
    }

    @PatchMapping("/{announcementId}/publish")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Publish announcement", description = "Publishes an announcement and records published_at and published_by")
    public ApiResponse<AnnouncementResponse> publish(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID announcementId
    ) {
        return ApiResponse.ok(announcementService.publish(auth, leagueId, announcementId));
    }

    @DeleteMapping("/{announcementId}")
    @PreAuthorize("hasAuthority('LEAGUE_WRITE')")
    @Operation(summary = "Delete announcement", description = "Deletes an announcement from the league")
    public ApiResponse<Void> delete(
            Authentication auth,
            @PathVariable UUID leagueId,
            @PathVariable UUID announcementId
    ) {
        announcementService.delete(auth, leagueId, announcementId);
        return ApiResponse.okMessage("Announcement deleted");
    }
}
