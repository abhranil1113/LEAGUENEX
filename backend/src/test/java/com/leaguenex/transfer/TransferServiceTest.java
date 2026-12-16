package com.leaguenex.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.transfer.application.TransferService;
import com.leaguenex.transfer.domain.PlayerTransfer;
import com.leaguenex.transfer.dto.TransferDtos.CreateTransferRequest;
import com.leaguenex.transfer.dto.TransferDtos.TransferResponse;
import com.leaguenex.transfer.infrastructure.PlayerTransferRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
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
class TransferServiceTest {

    @Mock
    private PlayerTransferRepository transferRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private TransferService transferService;
    private Authentication auth;
    private UUID userId;
    private UUID athleteId;
    private UUID fromTeamId;
    private UUID toTeamId;
    private UUID sportId;
    private UUID clubId;
    private UUID orgId;

    @BeforeEach
    void setUp() {
        transferService = new TransferService(transferRepository, scopedAccessService, jdbcTemplate);
        userId = UUID.randomUUID();
        athleteId = UUID.randomUUID();
        fromTeamId = UUID.randomUUID();
        toTeamId = UUID.randomUUID();
        sportId = UUID.randomUUID();
        clubId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void createTransferSucceeds() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForList(anyString(), eq(fromTeamId)))
                .thenReturn(List.of(Map.of("sport_id", sportId, "club_id", clubId, "status", "ACTIVE", "organization_id", orgId)));
        when(jdbcTemplate.queryForList(anyString(), eq(toTeamId)))
                .thenReturn(List.of(Map.of("sport_id", sportId, "club_id", clubId, "status", "ACTIVE", "organization_id", orgId)));
        when(jdbcTemplate.queryForList(eq("SELECT status FROM athletes WHERE id = ?"), eq(String.class), eq(athleteId)))
                .thenReturn(List.of("ACTIVE"));
        when(transferRepository.existsByAthleteIdAndStatusIn(athleteId, Set.of("REQUESTED", "UNDER_REVIEW", "APPROVED")))
                .thenReturn(false);
        when(transferRepository.save(any(PlayerTransfer.class))).thenAnswer(inv -> {
            PlayerTransfer t = inv.getArgument(0);
            t.setId(UUID.randomUUID());
            return t;
        });

        TransferResponse res = transferService.create(auth, new CreateTransferRequest(
                athleteId, fromTeamId, toTeamId, "PERMANENT", null,
                LocalDate.of(2026, 7, 1), null, new BigDecimal("100000.00"), "USD", "Summer move"), null);

        assertThat(res.status()).isEqualTo("REQUESTED");
        assertThat(res.sportId()).isEqualTo(sportId);
    }

    @Test
    void createTransferRejectsSameTeam() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);

        assertThatThrownBy(() -> transferService.create(auth, new CreateTransferRequest(
                athleteId, fromTeamId, fromTeamId, "PERMANENT", null, null, null, null, null, null), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void createTransferRejectsCrossSportTeams() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForList(anyString(), eq(fromTeamId)))
                .thenReturn(List.of(Map.of("sport_id", sportId, "club_id", clubId, "status", "ACTIVE", "organization_id", orgId)));
        when(jdbcTemplate.queryForList(anyString(), eq(toTeamId)))
                .thenReturn(List.of(Map.of("sport_id", UUID.randomUUID(), "club_id", clubId, "status", "ACTIVE", "organization_id", orgId)));

        assertThatThrownBy(() -> transferService.create(auth, new CreateTransferRequest(
                athleteId, fromTeamId, toTeamId, "PERMANENT", null, null, null, null, null, null), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void approveRejectsInvalidTransitionFromRequested() {
        UUID transferId = UUID.randomUUID();
        PlayerTransfer transfer = new PlayerTransfer();
        transfer.setId(transferId);
        transfer.setFromTeamId(fromTeamId);
        transfer.setToTeamId(toTeamId);
        transfer.setStatus("REQUESTED");

        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(transferRepository.findByIdForUpdate(transferId)).thenReturn(Optional.of(transfer));
        when(jdbcTemplate.queryForList(anyString(), eq(fromTeamId)))
                .thenReturn(List.of(Map.of("sport_id", sportId, "club_id", clubId, "status", "ACTIVE", "organization_id", orgId)));
        when(jdbcTemplate.queryForList(anyString(), eq(toTeamId)))
                .thenReturn(List.of(Map.of("sport_id", sportId, "club_id", clubId, "status", "ACTIVE", "organization_id", orgId)));

        assertThatThrownBy(() -> transferService.approve(auth, transferId, null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void completeApprovedTransferSucceeds() {
        UUID transferId = UUID.randomUUID();
        PlayerTransfer transfer = new PlayerTransfer();
        transfer.setId(transferId);
        transfer.setAthleteId(athleteId);
        transfer.setFromTeamId(fromTeamId);
        transfer.setToTeamId(toTeamId);
        transfer.setSportId(sportId);
        transfer.setStatus("APPROVED");

        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(transferRepository.findByIdForUpdate(transferId)).thenReturn(Optional.of(transfer));
        when(jdbcTemplate.queryForList(anyString(), eq(fromTeamId)))
                .thenReturn(List.of(Map.of("sport_id", sportId, "club_id", clubId, "status", "ACTIVE", "organization_id", orgId)));
        when(jdbcTemplate.queryForList(anyString(), eq(toTeamId)))
                .thenReturn(List.of(Map.of("sport_id", sportId, "club_id", clubId, "status", "ACTIVE", "organization_id", orgId)));
        when(transferRepository.save(any(PlayerTransfer.class))).thenAnswer(inv -> inv.getArgument(0));

        TransferResponse res = transferService.complete(auth, transferId, null);

        assertThat(res.status()).isEqualTo("COMPLETED");
        assertThat(res.completedAt()).isNotNull();
    }
}
