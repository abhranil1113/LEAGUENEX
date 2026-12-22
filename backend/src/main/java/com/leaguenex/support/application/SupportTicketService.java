package com.leaguenex.support.application;

import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.common.exception.NotFoundException;
import com.leaguenex.common.storage.FileStorageService;
import com.leaguenex.identity.application.ScopedAccessService;
import java.lang.management.ManagementFactory;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class SupportTicketService {

    private static final Set<String> ALLOWED_IMAGE_MIME = Set.of("image/jpeg", "image/jpg", "image/png", "image/webp");
    private final JdbcTemplate jdbcTemplate;
    private final FileStorageService fileStorageService;
    private final ScopedAccessService scopedAccessService;
    private final SimpMessagingTemplate messagingTemplate;

    public SupportTicketService(JdbcTemplate jdbcTemplate, FileStorageService fileStorageService,
                                ScopedAccessService scopedAccessService, SimpMessagingTemplate messagingTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.fileStorageService = fileStorageService;
        this.scopedAccessService = scopedAccessService;
        this.messagingTemplate = messagingTemplate;
    }

    private UUID currentUserId() {
        return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    private String currentUserRole() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", ""))
                .findFirst().orElse("USER");
    }

    @Transactional
    public Map<String, Object> submitTicket(String subject, String description, String category, String priority,
                                            String portalName, String moduleName, String pageUrl,
                                            String browserInfo, String appVersion, MultipartFile attachment) {
        if (subject == null || subject.isBlank() || description == null || description.isBlank()) {
            throw new BadRequestException("Subject and description are required");
        }
        String normPriority = priority == null || priority.isBlank() ? "NORMAL" : priority.trim().toUpperCase();
        if (!Set.of("LOW", "NORMAL", "HIGH", "CRITICAL").contains(normPriority)) {
            throw new BadRequestException("Invalid priority: " + priority);
        }

        String attachmentKey = null;
        if (attachment != null && !attachment.isEmpty()) {
            if (attachment.getSize() > 5L * 1024 * 1024) {
                throw new BadRequestException("Attachment exceeds 5 MB limit");
            }
            String mime = attachment.getContentType();
            if (mime == null || !ALLOWED_IMAGE_MIME.contains(mime.toLowerCase())) {
                throw new BadRequestException("Unsupported attachment image type: " + mime);
            }
            String ext = attachment.getOriginalFilename() != null && attachment.getOriginalFilename().contains(".")
                    ? attachment.getOriginalFilename().substring(attachment.getOriginalFilename().lastIndexOf('.')).toLowerCase()
                    : ".png";
            attachmentKey = "support/" + UUID.randomUUID() + ext;
            try {
                fileStorageService.store(attachmentKey, attachment.getBytes());
            } catch (Exception e) {
                throw new BadRequestException("Failed to store attachment");
            }
        }

        UUID ticketId = UUID.randomUUID();
        String ticketCode = "TKT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        UUID userId = currentUserId();
        String userRole = currentUserRole();

        jdbcTemplate.update("""
                INSERT INTO support_tickets
                (id, ticket_code, user_id, user_role, portal_name, module_name, category, priority, status,
                 subject, description, page_url, browser_info, app_version, attachment_key)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, ?, ?, ?)
                """, ticketId, ticketCode, userId, userRole, portalName, moduleName, category, normPriority,
                subject, description, pageUrl, browserInfo, appVersion, attachmentKey);

        jdbcTemplate.update(
                "INSERT INTO support_ticket_history (id, ticket_id, actor_id, from_status, to_status, note) VALUES (?, ?, ?, NULL, 'OPEN', 'Ticket created')",
                UUID.randomUUID(), ticketId, userId);

        notifySuperAdmins(ticketId, ticketCode, subject, category, normPriority, portalName, userRole);

        return Map.of("id", ticketId, "ticketCode", ticketCode, "status", "OPEN");
    }

    private void notifySuperAdmins(UUID ticketId, String ticketCode, String subject, String category,
                                   String priority, String portalName, String userRole) {
        List<UUID> superAdminIds = jdbcTemplate.queryForList("""
                SELECT DISTINCT ur.user_id
                FROM user_role_assignments ur
                JOIN roles r ON r.id = ur.role_id
                WHERE r.code = 'SUPER_ADMIN'
                """, UUID.class);
        String title = "[" + priority + "] New Support Ticket " + ticketCode + " (" + portalName + ")";
        String msg = subject + " | Category: " + category + " | Role: " + userRole + " | Link: /support?ticketId=" + ticketId;
        for (UUID adminId : superAdminIds) {
            jdbcTemplate.update("""
                    INSERT INTO notifications (id, user_id, type, title, message, is_read, created_at)
                    VALUES (?, ?, 'SUPPORT_TICKET', ?, ?, FALSE, NOW())
                    """, UUID.randomUUID(), adminId, title, msg);
        }
        messagingTemplate.convertAndSend("/topic/admin/support-tickets",
                Map.of("ticketId", ticketId, "ticketCode", ticketCode, "priority", priority, "portalName", portalName, "subject", subject));
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> myTickets() {
        return jdbcTemplate.queryForList(
                "SELECT id, ticket_code, portal_name, module_name, category, priority, status, subject, created_at, updated_at " +
                        "FROM support_tickets WHERE user_id = ? ORDER BY created_at DESC LIMIT 50",
                currentUserId());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getTicketDetail(UUID ticketId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM support_tickets WHERE id = ?", ticketId);
        if (rows.isEmpty()) throw new NotFoundException("Support ticket not found");
        Map<String, Object> ticket = rows.get(0);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin();
        if (!isSuperAdmin && !currentUserId().equals(ticket.get("user_id"))) {
            throw new ForbiddenException("Unauthorized to view this support ticket");
        }
        List<Map<String, Object>> messages = jdbcTemplate.queryForList(
                "SELECT * FROM support_ticket_messages WHERE ticket_id = ? " +
                        (isSuperAdmin ? "" : "AND is_internal_note = FALSE ") +
                        "ORDER BY created_at ASC",
                ticketId);
        List<Map<String, Object>> history = jdbcTemplate.queryForList(
                "SELECT * FROM support_ticket_history WHERE ticket_id = ? ORDER BY created_at ASC", ticketId);
        return Map.of("ticket", ticket, "messages", messages, "history", history);
    }

    @Transactional
    public Map<String, Object> replyToTicket(UUID ticketId, String message, boolean internalNote) {
        if (internalNote && !scopedAccessService.isSuperAdmin()) {
            throw new ForbiddenException("Only SUPER_ADMIN can add internal notes");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT user_id FROM support_tickets WHERE id = ?", ticketId);
        if (rows.isEmpty()) throw new NotFoundException("Support ticket not found");
        if (!scopedAccessService.isSuperAdmin() && !currentUserId().equals(rows.get(0).get("user_id"))) {
            throw new ForbiddenException("Unauthorized to reply to this ticket");
        }
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO support_ticket_messages (id, ticket_id, sender_id, sender_role, is_internal_note, message) VALUES (?, ?, ?, ?, ?, ?)",
                id, ticketId, currentUserId(), currentUserRole(), internalNote, message);
        jdbcTemplate.update("UPDATE support_tickets SET updated_at = NOW() WHERE id = ?", ticketId);
        return Map.of("id", id, "ticketId", ticketId);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> adminListTickets(String portal, String status, String priority, String search) {
        if (!scopedAccessService.isSuperAdmin()) {
            throw new ForbiddenException("Only SUPER_ADMIN can view all support tickets");
        }
        StringBuilder sql = new StringBuilder("SELECT * FROM support_tickets WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (portal != null && !portal.isBlank()) { sql.append(" AND portal_name = ? "); params.add(portal); }
        if (status != null && !status.isBlank()) { sql.append(" AND status = ? "); params.add(status.toUpperCase()); }
        if (priority != null && !priority.isBlank()) { sql.append(" AND priority = ? "); params.add(priority.toUpperCase()); }
        if (search != null && !search.isBlank()) {
            String like = "%" + search.trim().toLowerCase() + "%";
            sql.append(" AND (LOWER(ticket_code) LIKE ? OR LOWER(subject) LIKE ? OR LOWER(description) LIKE ?) ");
            params.add(like); params.add(like); params.add(like);
        }
        sql.append(" ORDER BY created_at DESC LIMIT 100");
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    @Transactional
    public Map<String, Object> adminUpdateStatus(UUID ticketId, String newStatus, String note) {
        if (!scopedAccessService.isSuperAdmin()) {
            throw new ForbiddenException("Only SUPER_ADMIN can update ticket status");
        }
        String norm = newStatus == null ? "" : newStatus.trim().toUpperCase();
        if (!Set.of("OPEN", "ACKNOWLEDGED", "IN_PROGRESS", "WAITING_FOR_USER", "RESOLVED", "CLOSED").contains(norm)) {
            throw new BadRequestException("Invalid ticket status: " + newStatus);
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT status FROM support_tickets WHERE id = ?", ticketId);
        if (rows.isEmpty()) throw new NotFoundException("Ticket not found");
        String oldStatus = String.valueOf(rows.get(0).get("status"));
        jdbcTemplate.update(
                "UPDATE support_tickets SET status = ?, resolved_at = CASE WHEN ? IN ('RESOLVED','CLOSED') THEN NOW() ELSE resolved_at END, updated_at = NOW() WHERE id = ?",
                norm, norm, ticketId);
        jdbcTemplate.update(
                "INSERT INTO support_ticket_history (id, ticket_id, actor_id, from_status, to_status, note) VALUES (?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), ticketId, currentUserId(), oldStatus, norm, note);
        return Map.of("ticketId", ticketId, "status", norm);
    }

    @Transactional
    public void logClientError(String portalName, String moduleName, String endpoint, Integer statusCode, Long responseTimeMs, String errorMessage) {
        jdbcTemplate.update("""
                INSERT INTO application_error_logs (id, portal_name, module_name, http_method, endpoint, status_code, response_time_ms, error_message, correlation_id)
                VALUES (?, ?, ?, 'CLIENT', ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), portalName, moduleName, endpoint, statusCode, responseTimeMs, errorMessage, UUID.randomUUID().toString());
    }

    @Transactional(readOnly = true)
    public Map<String, Object> adminGetHealthDashboard() {
        if (!scopedAccessService.isSuperAdmin()) {
            throw new ForbiddenException("Only SUPER_ADMIN can access application health dashboard");
        }
        Map<String, Object> ticketCounts = jdbcTemplate.queryForMap("""
                SELECT
                    COUNT(*) AS total_tickets,
                    COUNT(*) FILTER (WHERE status = 'OPEN') AS open_tickets,
                    COUNT(*) FILTER (WHERE priority IN ('HIGH','CRITICAL') AND status NOT IN ('RESOLVED','CLOSED')) AS critical_open,
                    COUNT(*) FILTER (WHERE status IN ('RESOLVED','CLOSED')) AS resolved_tickets
                FROM support_tickets
                """);
        Map<String, Object> errorCounts = jdbcTemplate.queryForMap("""
                SELECT
                    COUNT(*) AS total_logged_errors,
                    COALESCE(AVG(response_time_ms), 0) AS avg_response_time_ms
                FROM application_error_logs
                """);
        List<Map<String, Object>> recentErrors = jdbcTemplate.queryForList(
                "SELECT * FROM application_error_logs ORDER BY created_at DESC LIMIT 20");
        long uptimeMs = ManagementFactory.getRuntimeMXBean().getUptime();
        return Map.of(
                "uptimeMs", uptimeMs,
                "tickets", ticketCounts,
                "errors", errorCounts,
                "recentErrors", recentErrors
        );
    }
}
