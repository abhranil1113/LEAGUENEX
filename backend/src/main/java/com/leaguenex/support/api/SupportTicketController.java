package com.leaguenex.support.api;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.support.application.SupportTicketService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Support & APM", description = "Centralized support tickets and application performance monitoring")
public class SupportTicketController {

    private final SupportTicketService service;

    public SupportTicketController(SupportTicketService service) {
        this.service = service;
    }

    @PostMapping(value = "/support/tickets", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitTicket(
            @RequestParam String subject,
            @RequestParam String description,
            @RequestParam String category,
            @RequestParam(defaultValue = "NORMAL") String priority,
            @RequestParam String portalName,
            @RequestParam(required = false) String moduleName,
            @RequestParam(required = false) String pageUrl,
            @RequestParam(required = false) String browserInfo,
            @RequestParam(required = false) String appVersion,
            @RequestParam(value = "file", required = false) MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.ok(service.submitTicket(
                subject, description, category, priority, portalName, moduleName, pageUrl, browserInfo, appVersion, file)));
    }

    @GetMapping("/support/tickets/me")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<PageResponse<Map<String, Object>>>> myTickets(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(PageResponse.of(service.myTickets(), page, size)));
    }

    @GetMapping("/support/tickets/{ticketId}")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> ticketDetail(@PathVariable UUID ticketId) {
        return ResponseEntity.ok(ApiResponse.ok(service.getTicketDetail(ticketId)));
    }

    @PostMapping("/support/tickets/{ticketId}/reply")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reply(
            @PathVariable UUID ticketId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.replyToTicket(ticketId, body.get("message"), false)));
    }

    @GetMapping("/admin/support/tickets")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<PageResponse<Map<String, Object>>>> adminList(
            @RequestParam(required = false) String portal,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.ok(PageResponse.of(service.adminListTickets(portal, status, priority, search), page, size)));
    }

    @PatchMapping("/admin/support/tickets/{ticketId}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminUpdateStatus(
            @PathVariable UUID ticketId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.adminUpdateStatus(ticketId, body.get("status"), body.get("note"))));
    }

    @PostMapping("/admin/support/tickets/{ticketId}/internal-notes")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminInternalNote(
            @PathVariable UUID ticketId,
            @RequestBody Map<String, String> body) {
        return ResponseEntity.ok(ApiResponse.ok(service.replyToTicket(ticketId, body.get("message"), true)));
    }

    @PostMapping("/monitoring/client-errors")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<Map<String, Object>>> logClientError(@RequestBody Map<String, Object> body) {
        service.logClientError(
                String.valueOf(body.getOrDefault("portalName", "UNKNOWN")),
                body.get("moduleName") != null ? String.valueOf(body.get("moduleName")) : null,
                body.get("endpoint") != null ? String.valueOf(body.get("endpoint")) : null,
                body.get("statusCode") != null ? Integer.valueOf(String.valueOf(body.get("statusCode"))) : null,
                body.get("responseTimeMs") != null ? Long.valueOf(String.valueOf(body.get("responseTimeMs"))) : null,
                body.get("errorMessage") != null ? String.valueOf(body.get("errorMessage")) : null
        );
        return ResponseEntity.ok(ApiResponse.ok(Map.of("logged", true)));
    }

    @GetMapping("/admin/monitoring/health")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> adminHealth() {
        return ResponseEntity.ok(ApiResponse.ok(service.adminGetHealthDashboard()));
    }
}
