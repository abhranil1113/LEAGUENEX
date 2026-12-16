package com.leaguenex.registration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.registration.application.ContractService;
import com.leaguenex.registration.domain.PlayerContract;
import com.leaguenex.registration.dto.ContractDtos.ContractResponse;
import com.leaguenex.registration.dto.ContractDtos.CreateContractRequest;
import com.leaguenex.registration.dto.ContractDtos.UpdateContractRequest;
import com.leaguenex.registration.infrastructure.PlayerContractRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

@ExtendWith(MockitoExtension.class)
class ContractServiceTest {

    @TempDir
    java.nio.file.Path tempDir;

    @Mock
    private PlayerContractRepository contractRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private ContractService contractService;
    private Authentication auth;
    private UUID userId;
    private UUID teamId;
    private UUID clubId;
    private UUID orgId;
    private UUID athleteId;

    @BeforeEach
    void setUp() {
        contractService = new ContractService(contractRepository, scopedAccessService, jdbcTemplate, tempDir.toString());
        userId = UUID.randomUUID();
        teamId = UUID.randomUUID();
        clubId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        athleteId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void createContractSucceeds() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForList(anyString(), eq(teamId)))
                .thenReturn(List.of(Map.of("club_id", clubId, "organization_id", orgId)));
        when(jdbcTemplate.queryForList(eq("SELECT status FROM athletes WHERE id = ?"), eq(String.class), eq(athleteId)))
                .thenReturn(List.of("ACTIVE"));
        when(contractRepository.existsByContractNumber("CTR-2026-001")).thenReturn(false);
        when(contractRepository.save(any(PlayerContract.class))).thenAnswer(inv -> {
            PlayerContract c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        ContractResponse res = contractService.create(auth, new CreateContractRequest(
                athleteId, teamId, "CTR-2026-001", LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 12, 31), new BigDecimal("50000.00"), "USD"), null);

        assertThat(res.contractStatus()).isEqualTo("DRAFT");
        assertThat(res.contractNumber()).isEqualTo("CTR-2026-001");
    }

    @Test
    void activateRejectsOverlappingActiveContract() {
        UUID contractId = UUID.randomUUID();
        PlayerContract contract = new PlayerContract();
        contract.setId(contractId);
        contract.setAthleteId(athleteId);
        contract.setTeamId(teamId);
        contract.setStartDate(LocalDate.of(2026, 1, 1));
        contract.setEndDate(LocalDate.of(2026, 12, 31));
        contract.setContractStatus("DRAFT");

        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(contractRepository.findByIdForUpdate(contractId)).thenReturn(Optional.of(contract));
        when(jdbcTemplate.queryForList(anyString(), eq(teamId)))
                .thenReturn(List.of(Map.of("club_id", clubId, "organization_id", orgId)));
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(), any(), any(), any(), any()))
                .thenReturn(1);

        assertThatThrownBy(() -> contractService.activate(auth, contractId))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void updateRejectsNonDraftContract() {
        UUID contractId = UUID.randomUUID();
        PlayerContract contract = new PlayerContract();
        contract.setId(contractId);
        contract.setTeamId(teamId);
        contract.setContractStatus("ACTIVE");

        when(contractRepository.findByIdForUpdate(contractId)).thenReturn(Optional.of(contract));
        when(jdbcTemplate.queryForList(anyString(), eq(teamId)))
                .thenReturn(List.of(Map.of("club_id", clubId, "organization_id", orgId)));

        assertThatThrownBy(() -> contractService.update(auth, contractId, new UpdateContractRequest(
                "CTR-1", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), null, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void terminateActiveContractSucceeds() {
        UUID contractId = UUID.randomUUID();
        PlayerContract contract = new PlayerContract();
        contract.setId(contractId);
        contract.setTeamId(teamId);
        contract.setStartDate(LocalDate.of(2026, 1, 1));
        contract.setContractStatus("ACTIVE");

        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(contractRepository.findByIdForUpdate(contractId)).thenReturn(Optional.of(contract));
        when(jdbcTemplate.queryForList(anyString(), eq(teamId)))
                .thenReturn(List.of(Map.of("club_id", clubId, "organization_id", orgId)));
        when(contractRepository.save(any(PlayerContract.class))).thenAnswer(inv -> inv.getArgument(0));

        ContractResponse res = contractService.terminate(auth, contractId, "Mutual agreement");

        assertThat(res.contractStatus()).isEqualTo("TERMINATED");
    }
}
