package com.leaguenex.discipline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.discipline.application.DisciplinaryService;
import com.leaguenex.discipline.domain.DisciplinaryCase;
import com.leaguenex.discipline.dto.DisciplinaryDtos.ActionRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.CaseRequest;
import com.leaguenex.discipline.dto.DisciplinaryDtos.CaseResponse;
import com.leaguenex.discipline.dto.DisciplinaryDtos.ServeSuspensionRequest;
import com.leaguenex.discipline.infrastructure.DisciplinaryCaseRepository;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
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
class DisciplinaryServiceTest {

    @Mock
    private DisciplinaryCaseRepository caseRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private DisciplinaryService disciplinaryService;
    private Authentication auth;
    private UUID userId;
    private UUID caseId;
    private UUID compId;
    private UUID leagueId;
    private UUID orgId;

    @BeforeEach
    void setUp() {
        disciplinaryService = new DisciplinaryService(caseRepository, scopedAccessService, jdbcTemplate, new ObjectMapper());
        userId = UUID.randomUUID();
        caseId = UUID.randomUUID();
        compId = UUID.randomUUID();
        leagueId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void createCaseRejectsMismatchedSubjectIds() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);

        assertThatThrownBy(() -> disciplinaryService.createCase(auth, new CaseRequest(
                null, null, "ATHLETE", null, UUID.randomUUID(), null,
                "Misconduct", "Details", null), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void createCaseSucceeds() {
        UUID athleteId = UUID.randomUUID();
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(caseRepository.save(any(DisciplinaryCase.class))).thenAnswer(inv -> {
            DisciplinaryCase dc = inv.getArgument(0);
            dc.setId(caseId);
            return dc;
        });

        CaseResponse res = disciplinaryService.createCase(auth, new CaseRequest(
                null, null, "ATHLETE", athleteId, null, null,
                "Red Card", "Violent conduct", null), null);

        assertThat(res.status()).isEqualTo("OPEN");
        assertThat(res.athleteId()).isEqualTo(athleteId);
    }

    @Test
    void createActionRejectsFineWithoutCurrency() {
        DisciplinaryCase dc = new DisciplinaryCase();
        dc.setId(caseId);
        dc.setCompetitionId(compId);
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(caseRepository.findByIdForUpdate(caseId)).thenReturn(Optional.of(dc));
        when(jdbcTemplate.queryForList(anyString(), eq(compId)))
                .thenReturn(List.of(Map.of("league_id", leagueId, "organization_id", orgId)));

        assertThatThrownBy(() -> disciplinaryService.createAction(auth, caseId, new ActionRequest(
                "FINE", "Club fine", null, new BigDecimal("500.00"), null, null, null), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void serveSuspensionRejectsWhenAlreadyFullyServed() {
        UUID actionId = UUID.randomUUID();
        DisciplinaryCase dc = new DisciplinaryCase();
        dc.setId(caseId);

        when(jdbcTemplate.queryForList(eq("SELECT case_id FROM disciplinary_actions WHERE id = ?"), eq(UUID.class), eq(actionId)))
                .thenReturn(List.of(caseId));
        when(caseRepository.findByIdForUpdate(caseId)).thenReturn(Optional.of(dc));
        when(jdbcTemplate.queryForList(eq("SELECT action_type, suspension_matches FROM disciplinary_actions WHERE id = ?"), eq(actionId)))
                .thenReturn(List.of(Map.of("action_type", "SUSPENSION", "suspension_matches", 2)));
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM suspension_serving WHERE action_id = ? AND served = TRUE"),
                eq(Integer.class), eq(actionId))).thenReturn(2);

        assertThatThrownBy(() -> disciplinaryService.serveSuspension(
                auth, actionId, new ServeSuspensionRequest(UUID.randomUUID(), UUID.randomUUID())))
                .isInstanceOf(BusinessRuleException.class);
    }
}
