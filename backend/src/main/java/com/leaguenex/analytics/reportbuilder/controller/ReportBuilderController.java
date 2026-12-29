package com.leaguenex.analytics.reportbuilder.controller;

import com.leaguenex.analytics.reportbuilder.service.ReportBuilderService;
import com.leaguenex.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/analytics")
@Tag(name = "Advanced BI & Custom Report Builder", description = "Datasets, custom reports, execution, scheduling, and CSV exports")
public class ReportBuilderController {

    private final ReportBuilderService service;

    public ReportBuilderController(ReportBuilderService service) {
        this.service = service;
    }

    @GetMapping("/datasets")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> listDatasets() {
        return ApiResponse.ok(service.listDatasets());
    }

    @PostMapping("/reports")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createReport(
            Authentication auth, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createReport(auth, body)));
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> listReports(Authentication auth) {
        return ApiResponse.ok(service.listReports(auth));
    }

    @GetMapping("/reports/{reportId}")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> getReport(Authentication auth, @PathVariable UUID reportId) {
        return ApiResponse.ok(service.getReport(auth, reportId));
    }

    @PutMapping("/reports/{reportId}")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> updateReport(
            Authentication auth, @PathVariable UUID reportId, @RequestBody Map<String, Object> body) {
        return ApiResponse.ok(service.updateReport(auth, reportId, body));
    }

    @PostMapping("/reports/{reportId}/duplicate")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> duplicateReport(
            Authentication auth, @PathVariable UUID reportId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.duplicateReport(auth, reportId)));
    }

    @DeleteMapping("/reports/{reportId}")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Void> deleteReport(Authentication auth, @PathVariable UUID reportId) {
        service.deleteReport(auth, reportId);
        return ApiResponse.ok(null);
    }

    @PostMapping("/reports/preview")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> previewDataset(
            Authentication auth, @RequestParam String datasetId, @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(service.runSafeDatasetQuery(auth, datasetId, limit));
    }

    @PostMapping("/reports/{reportId}/execute")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> executeReport(
            Authentication auth, @PathVariable UUID reportId, @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.ok(service.executeReport(auth, reportId, limit));
    }

    @GetMapping("/reports/{reportId}/export")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<byte[]> exportCsv(Authentication auth, @PathVariable UUID reportId) {
        byte[] csv = service.exportCsv(auth, reportId);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename("report-" + reportId + ".csv", StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(csv);
    }

    @PostMapping("/reports/{reportId}/schedules")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createSchedule(
            Authentication auth, @PathVariable UUID reportId, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(service.createSchedule(auth, reportId, body)));
    }

    @GetMapping("/schedules")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> listSchedules(Authentication auth) {
        return ApiResponse.ok(service.listSchedules(auth));
    }

    @PostMapping("/comparisons/leagues")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> compareLeagues(
            Authentication auth, @RequestBody List<UUID> leagueIds) {
        return ApiResponse.ok(service.compareLeagues(auth, leagueIds));
    }

    @PostMapping("/comparisons/clubs")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN') or hasRole('CLUB_ADMIN')")
    public ApiResponse<Map<String, Object>> compareClubs(
            Authentication auth, @RequestBody List<UUID> clubIds) {
        return ApiResponse.ok(service.compareClubs(auth, clubIds));
    }

    @GetMapping("/attendance/forecast")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<Map<String, Object>> forecastAttendance(
            Authentication auth, @RequestParam UUID venueId) {
        return ApiResponse.ok(service.forecastAttendance(auth, venueId));
    }

    @GetMapping("/anomalies")
    @PreAuthorize("hasAuthority('ANALYTICS_READ') or hasRole('SUPER_ADMIN') or hasRole('LEAGUE_ADMIN')")
    public ApiResponse<List<Map<String, Object>>> detectAnomalies(
            Authentication auth, @RequestParam UUID leagueId) {
        return ApiResponse.ok(service.detectAnomalies(auth, leagueId));
    }
}
