package com.leaguenex.venue.application;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.venue.domain.Venue;
import com.leaguenex.venue.dto.VenueDtos.AvailabilityRequest;
import com.leaguenex.venue.dto.VenueDtos.AvailabilityResponse;
import com.leaguenex.venue.dto.VenueDtos.VenueRequest;
import com.leaguenex.venue.dto.VenueDtos.VenueResponse;
import com.leaguenex.venue.infrastructure.VenueRepository;
import jakarta.persistence.criteria.Predicate;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VenueService {

    private static final Set<String> VENUE_STATUSES = Set.of("ACTIVE", "MAINTENANCE", "INACTIVE");
    private static final Set<String> AVAILABILITY_STATUSES = Set.of("AVAILABLE", "BLOCKED", "MAINTENANCE");

    private final VenueRepository venueRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;

    public VenueService(
            VenueRepository venueRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate
    ) {
        this.venueRepository = venueRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public PageResponse<VenueResponse> list(
            Authentication auth,
            UUID organizationId,
            String status,
            String countryCode,
            String city,
            Pageable pageable
    ) {
        UUID userId = scopedAccessService.currentUserId(auth);
        boolean isSuperAdmin = scopedAccessService.isSuperAdmin(userId);
        List<UUID> accessibleOrgIds = isSuperAdmin ? List.of() : loadAccessibleOrgIds(userId);

        Specification<Venue> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!isSuperAdmin) {
                Predicate publicVenue = cb.isNull(root.get("organizationId"));
                if (accessibleOrgIds.isEmpty()) {
                    predicates.add(publicVenue);
                } else {
                    predicates.add(cb.or(publicVenue, root.get("organizationId").in(accessibleOrgIds)));
                }
            }
            if (organizationId != null) predicates.add(cb.equal(root.get("organizationId"), organizationId));
            if (status != null && !status.isBlank()) predicates.add(cb.equal(root.get("status"), status));
            if (countryCode != null && !countryCode.isBlank()) predicates.add(cb.equal(root.get("countryCode"), countryCode.toUpperCase()));
            if (city != null && !city.isBlank()) predicates.add(cb.like(cb.lower(root.get("city")), "%" + city.trim().toLowerCase() + "%"));
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<VenueResponse> page = venueRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public VenueResponse create(Authentication auth, VenueRequest req) {
        if (req.organizationId() != null) {
            scopedAccessService.requireOrganizationAccess(auth, req.organizationId());
            requireOrganizationExists(req.organizationId());
        }
        Venue venue = new Venue();
        applyFields(venue, req);
        venue.setStatus("ACTIVE");
        venue = venueRepository.save(venue);

        writeAuditLog(scopedAccessService.currentUserId(auth), "VENUE_CREATED", venue.getId());
        return toResponse(venue);
    }

    @Transactional(readOnly = true)
    public VenueResponse get(Authentication auth, UUID venueId) {
        return toResponse(requireVenueWithAccess(auth, venueId));
    }

    @Transactional
    public VenueResponse update(Authentication auth, UUID venueId, VenueRequest req) {
        Venue venue = requireVenueWithAccessForUpdate(auth, venueId);
        applyFields(venue, req);
        venue = venueRepository.save(venue);
        writeAuditLog(scopedAccessService.currentUserId(auth), "VENUE_UPDATED", venue.getId());
        return toResponse(venue);
    }

    @Transactional
    public VenueResponse updateStatus(Authentication auth, UUID venueId, String newStatus) {
        if (!VENUE_STATUSES.contains(newStatus)) {
            throw new BusinessRuleException("Invalid venue status: " + newStatus);
        }
        Venue venue = requireVenueWithAccessForUpdate(auth, venueId);
        venue.setStatus(newStatus);
        venue = venueRepository.save(venue);
        writeAuditLog(scopedAccessService.currentUserId(auth), "VENUE_STATUS_" + newStatus, venue.getId());
        return toResponse(venue);
    }

    @Transactional(readOnly = true)
    public List<AvailabilityResponse> listAvailability(Authentication auth, UUID venueId, Instant from, Instant to) {
        requireVenueWithAccess(auth, venueId);
        return jdbcTemplate.query(
                """
                SELECT id, venue_id, starts_at, ends_at, availability_status, reason, created_at
                FROM venue_availability
                WHERE venue_id = ?
                  AND (?::timestamptz IS NULL OR ends_at >= ?)
                  AND (?::timestamptz IS NULL OR starts_at <= ?)
                ORDER BY starts_at ASC
                """,
                (rs, rowNum) -> new AvailabilityResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("venue_id")),
                        rs.getTimestamp("starts_at").toInstant(),
                        rs.getTimestamp("ends_at").toInstant(),
                        rs.getString("availability_status"),
                        rs.getString("reason"),
                        rs.getTimestamp("created_at").toInstant()
                ),
                venueId,
                from != null ? Timestamp.from(from) : null,
                from != null ? Timestamp.from(from) : null,
                to != null ? Timestamp.from(to) : null,
                to != null ? Timestamp.from(to) : null
        );
    }

    @Transactional
    public AvailabilityResponse createAvailability(Authentication auth, UUID venueId, AvailabilityRequest req) {
        requireVenueWithAccessForUpdate(auth, venueId);
        validateTimestamps(req.startsAt(), req.endsAt());
        String status = normalizeAvailabilityStatus(req.availabilityStatus());
        checkAvailabilityConflicts(venueId, req.startsAt(), req.endsAt(), status, null);

        return jdbcTemplate.queryForObject(
                """
                INSERT INTO venue_availability (venue_id, starts_at, ends_at, availability_status, reason)
                VALUES (?, ?, ?, ?, ?)
                RETURNING id, venue_id, starts_at, ends_at, availability_status, reason, created_at
                """,
                (rs, rowNum) -> new AvailabilityResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("venue_id")),
                        rs.getTimestamp("starts_at").toInstant(),
                        rs.getTimestamp("ends_at").toInstant(),
                        rs.getString("availability_status"),
                        rs.getString("reason"),
                        rs.getTimestamp("created_at").toInstant()
                ),
                venueId, Timestamp.from(req.startsAt()), Timestamp.from(req.endsAt()), status, req.reason()
        );
    }

    @Transactional
    public AvailabilityResponse updateAvailability(Authentication auth, UUID venueId, UUID availabilityId, AvailabilityRequest req) {
        requireVenueWithAccessForUpdate(auth, venueId);
        validateTimestamps(req.startsAt(), req.endsAt());
        String status = normalizeAvailabilityStatus(req.availabilityStatus());
        checkAvailabilityConflicts(venueId, req.startsAt(), req.endsAt(), status, availabilityId);

        List<AvailabilityResponse> rows = jdbcTemplate.query(
                """
                UPDATE venue_availability
                SET starts_at = ?, ends_at = ?, availability_status = ?, reason = ?
                WHERE id = ? AND venue_id = ?
                RETURNING id, venue_id, starts_at, ends_at, availability_status, reason, created_at
                """,
                (rs, rowNum) -> new AvailabilityResponse(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("venue_id")),
                        rs.getTimestamp("starts_at").toInstant(),
                        rs.getTimestamp("ends_at").toInstant(),
                        rs.getString("availability_status"),
                        rs.getString("reason"),
                        rs.getTimestamp("created_at").toInstant()
                ),
                Timestamp.from(req.startsAt()), Timestamp.from(req.endsAt()), status, req.reason(),
                availabilityId, venueId
        );
        if (rows.isEmpty()) throw new ResourceNotFoundException("Venue availability window not found");
        return rows.getFirst();
    }

    @Transactional
    public void deleteAvailability(Authentication auth, UUID venueId, UUID availabilityId) {
        requireVenueWithAccessForUpdate(auth, venueId);
        int deleted = jdbcTemplate.update(
                "DELETE FROM venue_availability WHERE id = ? AND venue_id = ?",
                availabilityId, venueId
        );
        if (deleted == 0) throw new ResourceNotFoundException("Venue availability window not found");
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getSchedule(Authentication auth, UUID venueId) {
        requireVenueWithAccess(auth, venueId);
        return jdbcTemplate.queryForList(
                """
                SELECT f.id, f.competition_id, f.home_team_id, f.away_team_id,
                       f.scheduled_start, f.scheduled_end, f.status
                FROM fixtures f
                WHERE f.venue_id = ?
                  AND f.status IN ('SCHEDULED', 'CONFIRMED', 'IN_PROGRESS')
                ORDER BY f.scheduled_start ASC
                """,
                venueId
        );
    }

    private void checkAvailabilityConflicts(UUID venueId, Instant startsAt, Instant endsAt, String status, UUID excludeId) {
        Integer overlappingAvailability = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM venue_availability
                WHERE venue_id = ?
                  AND (?::uuid IS NULL OR id <> ?)
                  AND starts_at < ? AND ends_at > ?
                """,
                Integer.class,
                venueId, excludeId, excludeId, Timestamp.from(endsAt), Timestamp.from(startsAt)
        );
        if (overlappingAvailability != null && overlappingAvailability > 0) {
            throw new BusinessRuleException("Availability window overlaps an existing availability/blackout period");
        }
        if ("BLOCKED".equals(status) || "MAINTENANCE".equals(status)) {
            Integer conflictingFixtures = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*) FROM fixtures
                    WHERE venue_id = ?
                      AND status IN ('SCHEDULED', 'CONFIRMED', 'IN_PROGRESS')
                      AND scheduled_start < ? AND scheduled_end > ?
                    """,
                    Integer.class,
                    venueId, Timestamp.from(endsAt), Timestamp.from(startsAt)
            );
            if (conflictingFixtures != null && conflictingFixtures > 0) {
                throw new BusinessRuleException("Cannot block venue during scheduled or confirmed fixtures");
            }
        }
    }

    private Venue requireVenueWithAccess(Authentication auth, UUID venueId) {
        Venue venue = venueRepository.findById(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found"));
        if (venue.getOrganizationId() != null) {
            scopedAccessService.requireOrganizationAccess(auth, venue.getOrganizationId());
        }
        return venue;
    }

    private Venue requireVenueWithAccessForUpdate(Authentication auth, UUID venueId) {
        Venue venue = venueRepository.findByIdForUpdate(venueId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found"));
        if (venue.getOrganizationId() != null) {
            scopedAccessService.requireOrganizationAccess(auth, venue.getOrganizationId());
        }
        return venue;
    }

    private void applyFields(Venue venue, VenueRequest req) {
        venue.setOrganizationId(req.organizationId());
        venue.setName(req.name().trim());
        venue.setVenueType(req.venueType());
        venue.setAddressLine1(req.addressLine1());
        venue.setAddressLine2(req.addressLine2());
        venue.setCity(req.city());
        venue.setRegion(req.region());
        venue.setPostalCode(req.postalCode());
        venue.setCountryCode(req.countryCode());
        venue.setTimezone(req.timezone() != null && !req.timezone().isBlank() ? req.timezone().trim() : "UTC");
        venue.setLatitude(req.latitude());
        venue.setLongitude(req.longitude());
        venue.setCapacity(req.capacity());
    }

    private void requireOrganizationExists(UUID organizationId) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM organizations WHERE id = ?", Integer.class, organizationId);
        if (count == null || count == 0) throw new ResourceNotFoundException("Organization not found");
    }

    private void validateTimestamps(Instant startsAt, Instant endsAt) {
        if (!endsAt.isAfter(startsAt)) {
            throw new BusinessRuleException("endsAt must be after startsAt");
        }
    }

    private String normalizeAvailabilityStatus(String status) {
        String s = status != null ? status.trim().toUpperCase() : "AVAILABLE";
        if (!AVAILABILITY_STATUSES.contains(s)) {
            throw new BusinessRuleException("Invalid availabilityStatus: " + status);
        }
        return s;
    }

    private void writeAuditLog(UUID actorUserId, String action, UUID resourceId) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, ?, 'VENUE', ?)",
                actorUserId, action, resourceId
        );
    }

    private List<UUID> loadAccessibleOrgIds(UUID userId) {
        return jdbcTemplate.queryForList(
                """
                SELECT DISTINCT organization_id FROM (
                    SELECT organization_id FROM organization_memberships WHERE user_id = ? AND membership_status = 'ACTIVE'
                    UNION
                    SELECT organization_id FROM user_role_assignments WHERE user_id = ? AND organization_id IS NOT NULL
                      AND (expires_at IS NULL OR expires_at > now())
                ) orgs
                """,
                UUID.class,
                userId, userId
        );
    }

    private VenueResponse toResponse(Venue v) {
        return new VenueResponse(
                v.getId(), v.getOrganizationId(), v.getName(), v.getVenueType(),
                v.getAddressLine1(), v.getAddressLine2(), v.getCity(), v.getRegion(),
                v.getPostalCode(), v.getCountryCode(), v.getTimezone(),
                v.getLatitude(), v.getLongitude(), v.getCapacity(), v.getStatus(),
                v.getCreatedAt(), v.getUpdatedAt()
        );
    }
}
