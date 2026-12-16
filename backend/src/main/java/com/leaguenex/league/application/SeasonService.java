package com.leaguenex.league.application;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.league.domain.Season;
import com.leaguenex.league.dto.LeagueDtos.CreateSeasonRequest;
import com.leaguenex.league.dto.LeagueDtos.SeasonResponse;
import com.leaguenex.league.dto.LeagueDtos.UpdateSeasonRequest;
import com.leaguenex.league.infrastructure.SeasonRepository;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SeasonService {

    private static final Set<String> VALID_STATUSES = Set.of("PLANNED", "REGISTRATION_OPEN", "IN_PROGRESS", "COMPLETED", "CANCELLED");
    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            "PLANNED", Set.of("REGISTRATION_OPEN", "IN_PROGRESS", "CANCELLED"),
            "REGISTRATION_OPEN", Set.of("IN_PROGRESS", "CANCELLED"),
            "IN_PROGRESS", Set.of("COMPLETED", "CANCELLED"),
            "COMPLETED", Set.of(),
            "CANCELLED", Set.of()
    );

    private final SeasonRepository seasonRepository;
    private final LeagueService leagueService;

    public SeasonService(SeasonRepository seasonRepository, LeagueService leagueService) {
        this.seasonRepository = seasonRepository;
        this.leagueService = leagueService;
    }

    @Transactional(readOnly = true)
    public PageResponse<SeasonResponse> list(Authentication auth, UUID leagueId, Pageable pageable) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        Page<SeasonResponse> page = seasonRepository.findByLeagueId(leagueId, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public SeasonResponse create(Authentication auth, UUID leagueId, CreateSeasonRequest req) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        validateDates(req.startDate(), req.endDate());
        String name = req.name().trim();
        if (seasonRepository.existsByLeagueIdAndName(leagueId, name)) {
            throw new BusinessRuleException("Season name already exists in this league: " + name);
        }

        Season season = new Season();
        season.setLeagueId(leagueId);
        season.setName(name);
        season.setStartDate(req.startDate());
        season.setEndDate(req.endDate());
        season.setStatus("PLANNED");
        return toResponse(seasonRepository.save(season));
    }

    @Transactional(readOnly = true)
    public SeasonResponse get(Authentication auth, UUID leagueId, UUID seasonId) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        Season season = seasonRepository.findByIdAndLeagueId(seasonId, leagueId)
                .orElseThrow(() -> new ResourceNotFoundException("Season not found"));
        return toResponse(season);
    }

    @Transactional
    public SeasonResponse update(Authentication auth, UUID leagueId, UUID seasonId, UpdateSeasonRequest req) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        validateDates(req.startDate(), req.endDate());
        Season season = seasonRepository.findByIdAndLeagueId(seasonId, leagueId)
                .orElseThrow(() -> new ResourceNotFoundException("Season not found"));
        String name = req.name().trim();
        if (seasonRepository.existsByLeagueIdAndNameAndIdNot(leagueId, name, seasonId)) {
            throw new BusinessRuleException("Season name already exists in this league: " + name);
        }
        season.setName(name);
        season.setStartDate(req.startDate());
        season.setEndDate(req.endDate());
        return toResponse(seasonRepository.save(season));
    }

    @Transactional
    public SeasonResponse updateStatus(Authentication auth, UUID leagueId, UUID seasonId, String newStatus) {
        if (!VALID_STATUSES.contains(newStatus)) {
            throw new BusinessRuleException("Invalid season status: " + newStatus);
        }
        leagueService.requireLeagueWithAccess(auth, leagueId);
        Season season = seasonRepository.findByIdAndLeagueId(seasonId, leagueId)
                .orElseThrow(() -> new ResourceNotFoundException("Season not found"));
        Set<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(season.getStatus(), Set.of());
        if (!allowed.contains(newStatus)) {
            throw new BusinessRuleException("Invalid season status transition from " + season.getStatus() + " to " + newStatus);
        }
        season.setStatus(newStatus);
        return toResponse(seasonRepository.save(season));
    }

    private void validateDates(LocalDate start, LocalDate end) {
        if (end.isBefore(start)) {
            throw new BusinessRuleException("Season endDate must not be before startDate");
        }
    }

    private SeasonResponse toResponse(Season s) {
        return new SeasonResponse(
                s.getId(),
                s.getLeagueId(),
                s.getName(),
                s.getStartDate(),
                s.getEndDate(),
                s.getStatus(),
                s.getCreatedAt(),
                s.getUpdatedAt()
        );
    }
}
