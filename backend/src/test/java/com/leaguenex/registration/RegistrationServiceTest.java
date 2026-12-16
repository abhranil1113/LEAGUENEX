package com.leaguenex.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.registration.application.RegistrationService;
import com.leaguenex.registration.domain.AthleteRegistration;
import com.leaguenex.registration.dto.RegistrationDtos.BulkApproveResponse;
import com.leaguenex.registration.dto.RegistrationDtos.CreateRegistrationRequest;
import com.leaguenex.registration.dto.RegistrationDtos.RegistrationResponse;
import com.leaguenex.registration.infrastructure.AthleteRegistrationRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
class RegistrationServiceTest {

    @Mock
    private AthleteRegistrationRepository registrationRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private RegistrationService registrationService;
    private Authentication auth;
    private UUID userId;
    private UUID clubId;
    private UUID orgId;
    private UUID compId;
    private UUID teamId;
    private UUID athleteId;

    @BeforeEach
    void setUp() {
        registrationService = new RegistrationService(registrationRepository, scopedAccessService, jdbcTemplate);
        userId = UUID.randomUUID();
        clubId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        compId = UUID.randomUUID();
        teamId = UUID.randomUUID();
        athleteId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void createRegistrationSucceeds() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForList(anyString(), eq(teamId)))
                .thenReturn(List.of(Map.of("club_id", clubId, "organization_id", orgId)));
        when(jdbcTemplate.queryForList(eq("SELECT registration_status FROM competition_teams WHERE competition_id = ? AND team_id = ?"),
                eq(String.class), eq(compId), eq(teamId))).thenReturn(List.of("APPROVED"));
        when(jdbcTemplate.queryForList(eq("SELECT status FROM athletes WHERE id = ?"), eq(String.class), eq(athleteId)))
                .thenReturn(List.of("ACTIVE"));
        when(registrationRepository.existsByCompetitionIdAndAthleteIdAndStatusIn(compId, athleteId, Set.of("PENDING", "APPROVED")))
                .thenReturn(false);
        when(registrationRepository.existsByCompetitionIdAndTeamIdAndJerseyNumberAndStatus(compId, teamId, 10, "APPROVED"))
                .thenReturn(false);
        when(registrationRepository.save(any(AthleteRegistration.class))).thenAnswer(inv -> {
            AthleteRegistration r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });

        RegistrationResponse res = registrationService.create(
                auth, new CreateRegistrationRequest(compId, teamId, athleteId, 10), null);

        assertThat(res.status()).isEqualTo("PENDING");
        assertThat(res.jerseyNumber()).isEqualTo(10);
        verify(jdbcTemplate).update(
                eq("INSERT INTO registration_approvals (registration_id, action, action_by, comments) VALUES (?, ?, ?, ?)"),
                eq(res.id()), eq("SUBMITTED"), eq(userId), eq(null));
    }

    @Test
    void createRegistrationRejectsDuplicateActiveRegistration() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForList(anyString(), eq(teamId)))
                .thenReturn(List.of(Map.of("club_id", clubId, "organization_id", orgId)));
        when(jdbcTemplate.queryForList(eq("SELECT registration_status FROM competition_teams WHERE competition_id = ? AND team_id = ?"),
                eq(String.class), eq(compId), eq(teamId))).thenReturn(List.of("APPROVED"));
        when(jdbcTemplate.queryForList(eq("SELECT status FROM athletes WHERE id = ?"), eq(String.class), eq(athleteId)))
                .thenReturn(List.of("ACTIVE"));
        when(registrationRepository.existsByCompetitionIdAndAthleteIdAndStatusIn(compId, athleteId, Set.of("PENDING", "APPROVED")))
                .thenReturn(true);

        assertThatThrownBy(() -> registrationService.create(
                auth, new CreateRegistrationRequest(compId, teamId, athleteId, 10), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void approveRejectsNonPendingRegistration() {
        UUID regId = UUID.randomUUID();
        AthleteRegistration reg = new AthleteRegistration();
        reg.setId(regId);
        reg.setTeamId(teamId);
        reg.setStatus("APPROVED");

        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(registrationRepository.findByIdForUpdate(regId)).thenReturn(Optional.of(reg));
        when(jdbcTemplate.queryForList(anyString(), eq(teamId)))
                .thenReturn(List.of(Map.of("club_id", clubId, "organization_id", orgId)));

        assertThatThrownBy(() -> registrationService.approve(auth, regId, null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void bulkApproveReturnsPartialSuccess() {
        UUID validId = UUID.randomUUID();
        UUID invalidId = UUID.randomUUID();
        AthleteRegistration validReg = new AthleteRegistration();
        validReg.setId(validId);
        validReg.setCompetitionId(compId);
        validReg.setTeamId(teamId);
        validReg.setAthleteId(athleteId);
        validReg.setStatus("PENDING");

        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(registrationRepository.findByIdForUpdate(validId)).thenReturn(Optional.of(validReg));
        when(registrationRepository.findByIdForUpdate(invalidId)).thenReturn(Optional.empty());
        when(jdbcTemplate.queryForList(anyString(), eq(teamId)))
                .thenReturn(List.of(Map.of("club_id", clubId, "organization_id", orgId)));
        when(registrationRepository.save(any(AthleteRegistration.class))).thenAnswer(inv -> inv.getArgument(0));

        BulkApproveResponse res = registrationService.bulkApprove(auth, List.of(validId, invalidId));

        assertThat(res.approved()).hasSize(1);
        assertThat(res.failed()).hasSize(1);
        assertThat(res.failed().getFirst().registrationId()).isEqualTo(invalidId);
    }
}
