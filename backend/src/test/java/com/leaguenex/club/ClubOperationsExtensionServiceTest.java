package com.leaguenex.club;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.leaguenex.club.application.ClubOperationsExtensionService;
import com.leaguenex.common.exception.BadRequestException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ClubOperationsExtensionServiceTest {

    private JdbcTemplate jdbcTemplate;
    private ScopedAccessService scopedAccessService;
    private ClubOperationsExtensionService service;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        scopedAccessService = mock(ScopedAccessService.class);
        service = new ClubOperationsExtensionService(jdbcTemplate, scopedAccessService);
    }

    @Test
    void enforcesClubScopeAndRejectsInvalidReviewStatus() {
        UUID clubId = UUID.randomUUID();
        service.listStaffProfiles(clubId);
        verify(scopedAccessService).requireClubAccess(clubId);

        assertThrows(BadRequestException.class,
                () -> service.reviewComplianceDocument(UUID.randomUUID(), "INVALID_STATUS", "nope"));
    }
}
