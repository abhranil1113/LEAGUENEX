package com.leaguenex.ops11;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.leaguenex.commercial.application.CommercialOpsService;
import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.common.exception.ForbiddenException;
import com.leaguenex.common.exception.NotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.sportsops.application.SportsOpsService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class Ops11SecurityRegressionTest {

    private JdbcTemplate jdbcTemplate;
    private ScopedAccessService scopedAccessService;
    private SportsOpsService sportsOpsService;
    private CommercialOpsService commercialOpsService;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        scopedAccessService = mock(ScopedAccessService.class);
        sportsOpsService = new SportsOpsService(jdbcTemplate, scopedAccessService);
        commercialOpsService = new CommercialOpsService(jdbcTemplate, scopedAccessService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userId.toString(), "n/a", List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void athleteCannotViewAnotherAthletesMedicalClearances() {
        when(scopedAccessService.hasRole("ATHLETE")).thenReturn(true);
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), any(), eq(userId))).thenReturn(0L);
        assertThrows(ForbiddenException.class, () -> sportsOpsService.listAthleteClearances(UUID.randomUUID()));
    }

    @Test
    void coachCannotUpdateAnotherCoachsStrategy() {
        when(scopedAccessService.isSuperAdmin()).thenReturn(false);
        when(scopedAccessService.hasRole("COACH")).thenReturn(true);
        when(jdbcTemplate.update(anyString(), any(), any(), any(), any(), any(), eq(userId))).thenReturn(0);
        assertThrows(NotFoundException.class,
                () -> sportsOpsService.updateStrategy(UUID.randomUUID(), "New", null, null, null));
    }

    @Test
    void venueBookingRejectsInvalidTimeRangeAndOverlaps() {
        UUID venueId = UUID.randomUUID();
        assertThrows(BadRequestException.class,
                () -> commercialOpsService.bookVenueSlot(venueId, LocalDate.now(), LocalTime.of(14, 0), LocalTime.of(12, 0), BigDecimal.TEN));

        when(jdbcTemplate.queryForObject(contains("COUNT(*)"), eq(Long.class), any(), any(), any(), any())).thenReturn(1L);
        assertThrows(BadRequestException.class,
                () -> commercialOpsService.bookVenueSlot(venueId, LocalDate.now(), LocalTime.of(10, 0), LocalTime.of(12, 0), BigDecimal.TEN));
    }

    @Test
    void transferOfferRejectsNonPositiveAmountAndClosedListing() {
        UUID listingId = UUID.randomUUID();
        UUID clubId = UUID.randomUUID();
        assertThrows(BadRequestException.class,
                () -> commercialOpsService.submitTransferOffer(listingId, clubId, BigDecimal.ZERO, "msg"));

        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class), eq(listingId))).thenReturn(0L);
        assertThrows(BadRequestException.class,
                () -> commercialOpsService.submitTransferOffer(listingId, clubId, BigDecimal.valueOf(1000), "msg"));
    }

    @Test
    void prizePayoutRejectsOverAllocation() {
        UUID poolId = UUID.randomUUID();
        when(scopedAccessService.isSuperAdmin()).thenReturn(true);
        when(jdbcTemplate.queryForObject(contains("FOR UPDATE"), eq(BigDecimal.class), eq(poolId)))
                .thenReturn(BigDecimal.valueOf(1000));
        when(jdbcTemplate.queryForObject(contains("COALESCE(SUM"), eq(BigDecimal.class), eq(poolId)))
                .thenReturn(BigDecimal.valueOf(800));

        assertThrows(BadRequestException.class,
                () -> commercialOpsService.createPrizePayout(poolId, UUID.randomUUID(), BigDecimal.valueOf(300)));
    }
}
