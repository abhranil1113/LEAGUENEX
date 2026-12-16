package com.leaguenex.league.application;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.league.domain.TransferWindow;
import com.leaguenex.league.dto.LeagueDtos.CreateTransferWindowRequest;
import com.leaguenex.league.dto.LeagueDtos.TransferWindowResponse;
import com.leaguenex.league.dto.LeagueDtos.UpdateTransferWindowRequest;
import com.leaguenex.league.infrastructure.SeasonRepository;
import com.leaguenex.league.infrastructure.TransferWindowRepository;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferWindowService {

    private static final Set<String> VALID_WINDOW_TYPES = Set.of("PERMANENT", "LOAN", "EMERGENCY", "FREE_AGENT");

    private final TransferWindowRepository transferWindowRepository;
    private final SeasonRepository seasonRepository;
    private final LeagueService leagueService;

    public TransferWindowService(
            TransferWindowRepository transferWindowRepository,
            SeasonRepository seasonRepository,
            LeagueService leagueService
    ) {
        this.transferWindowRepository = transferWindowRepository;
        this.seasonRepository = seasonRepository;
        this.leagueService = leagueService;
    }

    @Transactional(readOnly = true)
    public PageResponse<TransferWindowResponse> list(Authentication auth, UUID leagueId, Pageable pageable) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        Page<TransferWindowResponse> page = transferWindowRepository.findByLeagueId(leagueId, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public TransferWindowResponse get(Authentication auth, UUID leagueId, UUID windowId) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        TransferWindow window = transferWindowRepository.findByIdAndLeagueId(windowId, leagueId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer window not found"));
        return toResponse(window);
    }

    @Transactional
    public TransferWindowResponse create(Authentication auth, UUID leagueId, CreateTransferWindowRequest req) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        validateTimestamps(req.startsAt(), req.endsAt());
        validateSeasonBelongsToLeague(leagueId, req.seasonId());
        String windowType = normalizeWindowType(req.windowType());
        String name = req.name().trim();

        if (transferWindowRepository.existsByLeagueIdAndSeasonIdAndName(leagueId, req.seasonId(), name)) {
            throw new BusinessRuleException("Transfer window name already exists for this league/season: " + name);
        }

        TransferWindow window = new TransferWindow();
        window.setLeagueId(leagueId);
        window.setSeasonId(req.seasonId());
        window.setName(name);
        window.setWindowType(windowType);
        window.setStartsAt(req.startsAt());
        window.setEndsAt(req.endsAt());
        window.setActive(true);
        return toResponse(transferWindowRepository.save(window));
    }

    @Transactional
    public TransferWindowResponse update(Authentication auth, UUID leagueId, UUID windowId, UpdateTransferWindowRequest req) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        validateTimestamps(req.startsAt(), req.endsAt());
        validateSeasonBelongsToLeague(leagueId, req.seasonId());
        String windowType = normalizeWindowType(req.windowType());
        String name = req.name().trim();

        TransferWindow window = transferWindowRepository.findByIdAndLeagueId(windowId, leagueId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer window not found"));
        if (transferWindowRepository.existsByLeagueIdAndSeasonIdAndNameAndIdNot(leagueId, req.seasonId(), name, windowId)) {
            throw new BusinessRuleException("Transfer window name already exists for this league/season: " + name);
        }
        window.setSeasonId(req.seasonId());
        window.setName(name);
        window.setWindowType(windowType);
        window.setStartsAt(req.startsAt());
        window.setEndsAt(req.endsAt());
        return toResponse(transferWindowRepository.save(window));
    }

    @Transactional
    public TransferWindowResponse setActive(Authentication auth, UUID leagueId, UUID windowId, boolean active) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        TransferWindow window = transferWindowRepository.findByIdAndLeagueId(windowId, leagueId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer window not found"));
        window.setActive(active);
        return toResponse(transferWindowRepository.save(window));
    }

    private void validateTimestamps(Instant startsAt, Instant endsAt) {
        if (!endsAt.isAfter(startsAt)) {
            throw new BusinessRuleException("Transfer window endsAt must be after startsAt");
        }
    }

    private void validateSeasonBelongsToLeague(UUID leagueId, UUID seasonId) {
        if (seasonId != null && seasonRepository.findByIdAndLeagueId(seasonId, leagueId).isEmpty()) {
            throw new BusinessRuleException("Season does not belong to the specified league");
        }
    }

    private String normalizeWindowType(String windowType) {
        String wt = windowType != null ? windowType.toUpperCase() : "PERMANENT";
        if (!VALID_WINDOW_TYPES.contains(wt)) {
            throw new BusinessRuleException("Invalid transfer window type: " + windowType);
        }
        return wt;
    }

    private TransferWindowResponse toResponse(TransferWindow tw) {
        return new TransferWindowResponse(
                tw.getId(),
                tw.getLeagueId(),
                tw.getSeasonId(),
                tw.getName(),
                tw.getWindowType(),
                tw.getStartsAt(),
                tw.getEndsAt(),
                tw.isActive(),
                tw.getCreatedAt()
        );
    }
}
