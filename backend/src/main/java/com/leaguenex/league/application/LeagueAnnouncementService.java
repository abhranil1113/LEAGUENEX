package com.leaguenex.league.application;

import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.websocket.WebSocketEvents.LeagueAnnouncementPublishedEvent;
import com.leaguenex.identity.application.ScopedAccessService;
import com.leaguenex.league.domain.LeagueAnnouncement;
import com.leaguenex.league.dto.LeagueDtos.AnnouncementResponse;
import com.leaguenex.league.dto.LeagueDtos.CreateAnnouncementRequest;
import com.leaguenex.league.dto.LeagueDtos.UpdateAnnouncementRequest;
import com.leaguenex.league.infrastructure.LeagueAnnouncementRepository;
import com.leaguenex.league.infrastructure.SeasonRepository;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LeagueAnnouncementService {

    private static final Set<String> VALID_PRIORITIES = Set.of("LOW", "NORMAL", "HIGH", "URGENT");

    private final LeagueAnnouncementRepository announcementRepository;
    private final SeasonRepository seasonRepository;
    private final LeagueService leagueService;
    private final ScopedAccessService scopedAccessService;
    private final ApplicationEventPublisher eventPublisher;

    public LeagueAnnouncementService(
            LeagueAnnouncementRepository announcementRepository,
            SeasonRepository seasonRepository,
            LeagueService leagueService,
            ScopedAccessService scopedAccessService
    ) {
        this(announcementRepository, seasonRepository, leagueService, scopedAccessService, null);
    }

    @Autowired
    public LeagueAnnouncementService(
            LeagueAnnouncementRepository announcementRepository,
            SeasonRepository seasonRepository,
            LeagueService leagueService,
            ScopedAccessService scopedAccessService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.announcementRepository = announcementRepository;
        this.seasonRepository = seasonRepository;
        this.leagueService = leagueService;
        this.scopedAccessService = scopedAccessService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public PageResponse<AnnouncementResponse> list(Authentication auth, UUID leagueId, Pageable pageable) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        Page<AnnouncementResponse> page = announcementRepository.findByLeagueId(leagueId, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public AnnouncementResponse get(Authentication auth, UUID leagueId, UUID announcementId) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        LeagueAnnouncement announcement = announcementRepository.findByIdAndLeagueId(announcementId, leagueId)
                .orElseThrow(() -> new ResourceNotFoundException("Announcement not found"));
        return toResponse(announcement);
    }

    @Transactional
    public AnnouncementResponse create(Authentication auth, UUID leagueId, CreateAnnouncementRequest req) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        validateSeasonBelongsToLeague(leagueId, req.seasonId());
        String priority = normalizePriority(req.priority());

        LeagueAnnouncement announcement = new LeagueAnnouncement();
        announcement.setLeagueId(leagueId);
        announcement.setSeasonId(req.seasonId());
        announcement.setTitle(req.title().trim());
        announcement.setBody(req.body().trim());
        announcement.setPriority(priority);
        announcement.setExpiresAt(req.expiresAt());
        LeagueAnnouncement saved = announcementRepository.save(announcement);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new LeagueAnnouncementPublishedEvent(
                    leagueId, saved.getId(), saved.getTitle(), saved.getPriority(), saved.getPublishedAt()));
        }
        return toResponse(saved);
    }

    @Transactional
    public AnnouncementResponse update(Authentication auth, UUID leagueId, UUID announcementId, UpdateAnnouncementRequest req) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        validateSeasonBelongsToLeague(leagueId, req.seasonId());
        String priority = normalizePriority(req.priority());

        LeagueAnnouncement announcement = announcementRepository.findByIdAndLeagueId(announcementId, leagueId)
                .orElseThrow(() -> new ResourceNotFoundException("Announcement not found"));
        if (announcement.getPublishedAt() != null && req.expiresAt() != null && req.expiresAt().isBefore(announcement.getPublishedAt())) {
            throw new BusinessRuleException("Announcement expiresAt cannot be before publishedAt");
        }
        announcement.setSeasonId(req.seasonId());
        announcement.setTitle(req.title().trim());
        announcement.setBody(req.body().trim());
        announcement.setPriority(priority);
        announcement.setExpiresAt(req.expiresAt());
        LeagueAnnouncement saved = announcementRepository.save(announcement);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new LeagueAnnouncementPublishedEvent(
                    leagueId, saved.getId(), saved.getTitle(), saved.getPriority(), saved.getPublishedAt()));
        }
        return toResponse(saved);
    }

    @Transactional
    public AnnouncementResponse publish(Authentication auth, UUID leagueId, UUID announcementId) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        LeagueAnnouncement announcement = announcementRepository.findByIdAndLeagueId(announcementId, leagueId)
                .orElseThrow(() -> new ResourceNotFoundException("Announcement not found"));
        Instant now = Instant.now();
        if (announcement.getExpiresAt() != null && announcement.getExpiresAt().isBefore(now)) {
            throw new BusinessRuleException("Cannot publish an already-expired announcement");
        }
        if (announcement.getPublishedAt() == null) {
            announcement.setPublishedAt(now);
            announcement.setPublishedBy(scopedAccessService.currentUserId(auth));
        }
        LeagueAnnouncement saved = announcementRepository.save(announcement);
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new LeagueAnnouncementPublishedEvent(
                    leagueId, saved.getId(), saved.getTitle(), saved.getPriority(), saved.getPublishedAt()));
        }
        return toResponse(saved);
    }

    @Transactional
    public void delete(Authentication auth, UUID leagueId, UUID announcementId) {
        leagueService.requireLeagueWithAccess(auth, leagueId);
        LeagueAnnouncement announcement = announcementRepository.findByIdAndLeagueId(announcementId, leagueId)
                .orElseThrow(() -> new ResourceNotFoundException("Announcement not found"));
        announcementRepository.delete(announcement);
    }

    private void validateSeasonBelongsToLeague(UUID leagueId, UUID seasonId) {
        if (seasonId != null && seasonRepository.findByIdAndLeagueId(seasonId, leagueId).isEmpty()) {
            throw new BusinessRuleException("Season does not belong to the specified league");
        }
    }

    private String normalizePriority(String priority) {
        String p = priority != null ? priority.toUpperCase() : "NORMAL";
        if (!VALID_PRIORITIES.contains(p)) {
            throw new BusinessRuleException("Invalid announcement priority: " + priority);
        }
        return p;
    }

    private AnnouncementResponse toResponse(LeagueAnnouncement a) {
        return new AnnouncementResponse(
                a.getId(),
                a.getLeagueId(),
                a.getSeasonId(),
                a.getTitle(),
                a.getBody(),
                a.getPriority(),
                a.getPublishedAt(),
                a.getExpiresAt(),
                a.getPublishedBy(),
                a.getCreatedAt(),
                a.getUpdatedAt()
        );
    }
}
