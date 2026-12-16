package com.leaguenex.venue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.venue.application.VenueService;
import com.leaguenex.venue.domain.Venue;
import com.leaguenex.venue.dto.VenueDtos.AvailabilityRequest;
import com.leaguenex.venue.dto.VenueDtos.VenueRequest;
import com.leaguenex.venue.dto.VenueDtos.VenueResponse;
import com.leaguenex.venue.infrastructure.VenueRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class VenueServiceTest {

    @Mock
    private VenueRepository venueRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private VenueService venueService;
    private Authentication auth;
    private UUID userId;
    private UUID orgId;
    private UUID venueId;

    @BeforeEach
    void setUp() {
        venueService = new VenueService(venueRepository, scopedAccessService, jdbcTemplate);
        userId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        venueId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void createVenueSucceeds() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM organizations WHERE id = ?"), eq(Integer.class), eq(orgId)))
                .thenReturn(1);
        when(venueRepository.save(any(Venue.class))).thenAnswer(inv -> {
            Venue v = inv.getArgument(0);
            v.setId(venueId);
            return v;
        });

        VenueResponse res = venueService.create(auth, new VenueRequest(
                orgId, "Wankhede Stadium", "STADIUM", null, null, "Mumbai", null, null, "IN",
                "Asia/Kolkata", null, null, 33000));

        assertThat(res.status()).isEqualTo("ACTIVE");
        assertThat(res.capacity()).isEqualTo(33000);
    }

    @Test
    void createAvailabilityRejectsOverlappingWindow() {
        Venue venue = new Venue();
        venue.setId(venueId);
        venue.setOrganizationId(orgId);
        when(venueRepository.findByIdForUpdate(venueId)).thenReturn(Optional.of(venue));
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(venueId), any(), any(), any(), any()))
                .thenReturn(1);

        Instant now = Instant.now();
        assertThatThrownBy(() -> venueService.createAvailability(
                auth, venueId, new AvailabilityRequest(now, now.plusSeconds(3600), "BLOCKED", "Maintenance")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void createBlockedAvailabilityRejectsConflictingFixture() {
        Venue venue = new Venue();
        venue.setId(venueId);
        venue.setOrganizationId(orgId);
        when(venueRepository.findByIdForUpdate(venueId)).thenReturn(Optional.of(venue));
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(venueId), any(), any(), any(), any()))
                .thenReturn(0);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(venueId), any(), any()))
                .thenReturn(1);

        Instant now = Instant.now();
        assertThatThrownBy(() -> venueService.createAvailability(
                auth, venueId, new AvailabilityRequest(now, now.plusSeconds(3600), "MAINTENANCE", "Pitch repair")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void getVenueRejectsCrossOrgAccess() {
        Venue venue = new Venue();
        venue.setId(venueId);
        venue.setOrganizationId(orgId);
        when(venueRepository.findById(venueId)).thenReturn(Optional.of(venue));
        doThrow(new UnauthorizedOperationException("Access denied"))
                .when(scopedAccessService).requireOrganizationAccess(auth, orgId);

        assertThatThrownBy(() -> venueService.get(auth, venueId))
                .isInstanceOf(UnauthorizedOperationException.class);
    }
}
