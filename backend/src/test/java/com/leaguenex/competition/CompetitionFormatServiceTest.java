package com.leaguenex.competition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.competition.application.CompetitionFormatService;
import com.leaguenex.competition.domain.CompetitionFormat;
import com.leaguenex.competition.dto.CompetitionFormatDtos.CompetitionFormatResponse;
import com.leaguenex.competition.dto.CompetitionFormatDtos.CreateCompetitionFormatRequest;
import com.leaguenex.competition.dto.CompetitionFormatDtos.UpdateCompetitionFormatRequest;
import com.leaguenex.competition.infrastructure.CompetitionFormatRepository;
import com.leaguenex.identity.application.ScopedAccessService;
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
class CompetitionFormatServiceTest {

    @Mock
    private CompetitionFormatRepository formatRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private CompetitionFormatService formatService;
    private Authentication auth;
    private UUID userId;
    private UUID sportId;

    @BeforeEach
    void setUp() {
        formatService = new CompetitionFormatService(formatRepository, scopedAccessService, jdbcTemplate, new ObjectMapper());
        userId = UUID.randomUUID();
        sportId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void createFormatSucceeds() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(jdbcTemplate.queryForList(eq("SELECT is_active FROM sports WHERE id = ?"), eq(Boolean.class), eq(sportId)))
                .thenReturn(List.of(true));
        when(formatRepository.existsBySportIdAndCode(sportId, "DOUBLE_RR")).thenReturn(false);
        when(formatRepository.save(any(CompetitionFormat.class))).thenAnswer(inv -> {
            CompetitionFormat cf = inv.getArgument(0);
            cf.setId(UUID.randomUUID());
            return cf;
        });

        CompetitionFormatResponse res = formatService.create(auth, new CreateCompetitionFormatRequest(
                sportId, "double_rr", "Double Round Robin", "Home and away", "ROUND_ROBIN", "{\"legs\":2}"));

        assertThat(res.code()).isEqualTo("DOUBLE_RR");
        assertThat(res.active()).isTrue();
    }

    @Test
    void createFormatRejectsEvenBestOfSeries() {
        when(jdbcTemplate.queryForList(eq("SELECT is_active FROM sports WHERE id = ?"), eq(Boolean.class), eq(sportId)))
                .thenReturn(List.of(true));

        assertThatThrownBy(() -> formatService.create(auth, new CreateCompetitionFormatRequest(
                sportId, "BO4", "Best of 4", null, "BEST_OF_SERIES", "{\"bestOf\":4}")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void updateRejectsFormatTypeChangeWhenActiveCompetitionsExist() {
        UUID formatId = UUID.randomUUID();
        CompetitionFormat existing = new CompetitionFormat();
        existing.setId(formatId);
        existing.setSportId(sportId);
        existing.setCode("RR");
        existing.setFormatType("ROUND_ROBIN");

        when(formatRepository.findByIdForUpdate(formatId)).thenReturn(Optional.of(existing));
        when(formatRepository.existsBySportIdAndCodeAndIdNot(sportId, "KO", formatId)).thenReturn(false);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(formatId))).thenReturn(2);

        assertThatThrownBy(() -> formatService.update(auth, formatId, new UpdateCompetitionFormatRequest(
                "KO", "Knockout", null, "KNOCKOUT", "{}")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void deactivateSucceeds() {
        UUID formatId = UUID.randomUUID();
        CompetitionFormat existing = new CompetitionFormat();
        existing.setId(formatId);
        existing.setSportId(sportId);
        existing.setCode("RR");
        existing.setFormatType("ROUND_ROBIN");
        existing.setActive(true);

        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(formatRepository.findByIdForUpdate(formatId)).thenReturn(Optional.of(existing));
        when(formatRepository.save(any(CompetitionFormat.class))).thenAnswer(inv -> inv.getArgument(0));

        CompetitionFormatResponse res = formatService.deactivate(auth, formatId);

        assertThat(res.active()).isFalse();
    }
}
