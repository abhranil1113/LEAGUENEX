package com.leaguenex.athlete;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.leaguenex.athlete.application.AthleteService;
import com.leaguenex.athlete.domain.Athlete;
import com.leaguenex.athlete.dto.AthleteDtos.AthleteResponse;
import com.leaguenex.athlete.dto.AthleteDtos.CreateAthleteRequest;
import com.leaguenex.athlete.dto.AthleteDtos.CreateSportProfileRequest;
import com.leaguenex.athlete.dto.AthleteDtos.VerifyDocumentRequest;
import com.leaguenex.athlete.infrastructure.AthleteRepository;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.identity.application.ScopedAccessService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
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
class AthleteServiceTest {

    @TempDir
    java.nio.file.Path tempDir;

    @Mock
    private AthleteRepository athleteRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private AthleteService athleteService;
    private Authentication auth;
    private UUID userId;
    private UUID athleteId;

    @BeforeEach
    void setUp() {
        athleteService = new AthleteService(athleteRepository, scopedAccessService, jdbcTemplate, tempDir.toString());
        userId = UUID.randomUUID();
        athleteId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void createAthleteSucceeds() {
        when(athleteRepository.existsByEmailIgnoreCase("virat@example.com")).thenReturn(false);
        when(athleteRepository.existsByFirstNameIgnoreCaseAndLastNameIgnoreCaseAndDateOfBirth("Virat", "Kohli", LocalDate.of(1988, 11, 5)))
                .thenReturn(false);
        when(athleteRepository.save(any(Athlete.class))).thenAnswer(inv -> {
            Athlete a = inv.getArgument(0);
            a.setId(athleteId);
            return a;
        });

        AthleteResponse res = athleteService.create(new CreateAthleteRequest(
                "Virat", "Kohli", null, LocalDate.of(1988, 11, 5), "MALE", "IN", "Virat@Example.com", null, null));

        assertThat(res.status()).isEqualTo("ACTIVE");
        assertThat(res.email()).isEqualTo("virat@example.com");
    }

    @Test
    void createAthleteRejectsDuplicateEmail() {
        when(athleteRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);

        assertThatThrownBy(() -> athleteService.create(new CreateAthleteRequest(
                "Alex", "Morgan", null, null, "FEMALE", "US", "dup@example.com", null, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void getAthleteRejectsUnauthorizedCrossOrgAccess() {
        Athlete athlete = new Athlete();
        athlete.setId(athleteId);
        when(athleteRepository.findById(athleteId)).thenReturn(Optional.of(athlete));
        doThrow(new UnauthorizedOperationException("Access denied"))
                .when(scopedAccessService).requireAthleteAccess(auth, athleteId);

        assertThatThrownBy(() -> athleteService.get(auth, athleteId))
                .isInstanceOf(UnauthorizedOperationException.class);
    }

    @Test
    void createSportProfileRejectsDuplicateSport() {
        UUID sportId = UUID.randomUUID();
        Athlete athlete = new Athlete();
        athlete.setId(athleteId);
        when(athleteRepository.findById(athleteId)).thenReturn(Optional.of(athlete));
        when(jdbcTemplate.queryForList(eq("SELECT is_active FROM sports WHERE id = ?"), eq(Boolean.class), eq(sportId)))
                .thenReturn(List.of(true));
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM athlete_sport_profiles WHERE athlete_id = ? AND sport_id = ?"),
                eq(Integer.class), eq(athleteId), eq(sportId))).thenReturn(1);

        assertThatThrownBy(() -> athleteService.createSportProfile(auth, athleteId, new CreateSportProfileRequest(
                sportId, "REG-1", "BATTER", null, "RIGHT", new BigDecimal("175.00"), new BigDecimal("70.00"), null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void verifyDocumentRequiresReasonOnRejection() {
        Athlete athlete = new Athlete();
        athlete.setId(athleteId);
        when(athleteRepository.findById(athleteId)).thenReturn(Optional.of(athlete));

        assertThatThrownBy(() -> athleteService.verifyDocument(
                auth, athleteId, UUID.randomUUID(), new VerifyDocumentRequest("REJECTED", " ")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void linkUserRejectsAlreadyLinkedUser() {
        Athlete athlete = new Athlete();
        athlete.setId(athleteId);
        when(athleteRepository.findById(athleteId)).thenReturn(Optional.of(athlete));
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM users WHERE id = ? AND deleted_at IS NULL"),
                eq(Integer.class), eq(userId))).thenReturn(1);
        when(jdbcTemplate.queryForObject(eq("SELECT COUNT(*) FROM athlete_user_links WHERE athlete_id = ? OR user_id = ?"),
                eq(Integer.class), eq(athleteId), eq(userId))).thenReturn(1);

        assertThatThrownBy(() -> athleteService.linkUser(auth, athleteId, userId))
                .isInstanceOf(BusinessRuleException.class);
    }
}
