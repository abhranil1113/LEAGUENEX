package com.leaguenex.competition.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.competition.domain.CompetitionFormat;
import com.leaguenex.competition.dto.CompetitionFormatDtos.CompetitionFormatResponse;
import com.leaguenex.competition.dto.CompetitionFormatDtos.CreateCompetitionFormatRequest;
import com.leaguenex.competition.dto.CompetitionFormatDtos.UpdateCompetitionFormatRequest;
import com.leaguenex.competition.infrastructure.CompetitionFormatRepository;
import com.leaguenex.identity.application.ScopedAccessService;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompetitionFormatService {

    private static final Set<String> FORMAT_TYPES = Set.of(
            "ROUND_ROBIN", "KNOCKOUT", "GROUP_AND_KNOCKOUT", "BEST_OF_SERIES", "CUSTOM"
    );

    private final CompetitionFormatRepository formatRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public CompetitionFormatService(
            CompetitionFormatRepository formatRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper
    ) {
        this.formatRepository = formatRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<CompetitionFormatResponse> list(
            UUID sportId,
            String formatType,
            Boolean isActive,
            Pageable pageable
    ) {
        String normalizedType = formatType != null && !formatType.isBlank() ? normalizeFormatType(formatType) : null;
        Specification<CompetitionFormat> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (sportId != null) predicates.add(cb.equal(root.get("sportId"), sportId));
            if (normalizedType != null) predicates.add(cb.equal(root.get("formatType"), normalizedType));
            if (isActive != null) predicates.add(cb.equal(root.get("active"), isActive));
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        Page<CompetitionFormatResponse> page = formatRepository.findAll(spec, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public CompetitionFormatResponse get(UUID formatId) {
        CompetitionFormat format = formatRepository.findById(formatId)
                .orElseThrow(() -> new ResourceNotFoundException("Competition format not found"));
        return toResponse(format);
    }

    @Transactional
    public CompetitionFormatResponse create(Authentication auth, CreateCompetitionFormatRequest req) {
        requireActiveSportExists(req.sportId());
        String code = req.code().trim().toUpperCase();
        String formatType = normalizeFormatType(req.formatType());
        String configJson = validateAndNormalizeConfig(req.formatConfig(), formatType);

        if (formatRepository.existsBySportIdAndCode(req.sportId(), code)) {
            throw new BusinessRuleException("Competition format code already exists for this sport: " + code);
        }

        CompetitionFormat format = new CompetitionFormat();
        format.setSportId(req.sportId());
        format.setCode(code);
        format.setName(req.name().trim());
        format.setDescription(req.description());
        format.setFormatType(formatType);
        format.setFormatConfig(configJson);
        format.setActive(true);
        format = formatRepository.save(format);

        writeAuditLog(scopedAccessService.currentUserId(auth), "COMPETITION_FORMAT_CREATED", format.getId());
        return toResponse(format);
    }

    @Transactional
    public CompetitionFormatResponse update(Authentication auth, UUID formatId, UpdateCompetitionFormatRequest req) {
        CompetitionFormat format = formatRepository.findByIdForUpdate(formatId)
                .orElseThrow(() -> new ResourceNotFoundException("Competition format not found"));

        String code = req.code().trim().toUpperCase();
        String formatType = normalizeFormatType(req.formatType());
        String configJson = validateAndNormalizeConfig(req.formatConfig(), formatType);

        if (formatRepository.existsBySportIdAndCodeAndIdNot(format.getSportId(), code, formatId)) {
            throw new BusinessRuleException("Competition format code already exists for this sport: " + code);
        }

        if (!format.getFormatType().equals(formatType)) {
            Integer activeCompetitions = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*) FROM competitions
                    WHERE format_id = ? AND status IN ('REGISTRATION_OPEN', 'SCHEDULED', 'IN_PROGRESS')
                    """,
                    Integer.class,
                    formatId
            );
            if (activeCompetitions != null && activeCompetitions > 0) {
                throw new BusinessRuleException("Cannot change formatType while active competitions use this format");
            }
        }

        format.setCode(code);
        format.setName(req.name().trim());
        format.setDescription(req.description());
        format.setFormatType(formatType);
        format.setFormatConfig(configJson);
        format = formatRepository.save(format);

        writeAuditLog(scopedAccessService.currentUserId(auth), "COMPETITION_FORMAT_UPDATED", format.getId());
        return toResponse(format);
    }

    @Transactional
    public CompetitionFormatResponse deactivate(Authentication auth, UUID formatId) {
        CompetitionFormat format = formatRepository.findByIdForUpdate(formatId)
                .orElseThrow(() -> new ResourceNotFoundException("Competition format not found"));
        format.setActive(false);
        format = formatRepository.save(format);

        writeAuditLog(scopedAccessService.currentUserId(auth), "COMPETITION_FORMAT_DEACTIVATED", format.getId());
        return toResponse(format);
    }

    private void requireActiveSportExists(UUID sportId) {
        List<Boolean> flags = jdbcTemplate.queryForList("SELECT is_active FROM sports WHERE id = ?", Boolean.class, sportId);
        if (flags.isEmpty()) throw new ResourceNotFoundException("Sport not found");
        if (!Boolean.TRUE.equals(flags.getFirst())) throw new BusinessRuleException("Sport is not active");
    }

    private String normalizeFormatType(String formatType) {
        String ft = formatType.trim().toUpperCase();
        if (!FORMAT_TYPES.contains(ft)) {
            throw new BusinessRuleException("Invalid formatType: " + formatType);
        }
        return ft;
    }

    private String validateAndNormalizeConfig(String rawJson, String formatType) {
        if (rawJson == null || rawJson.isBlank()) {
            return "{}";
        }
        try {
            JsonNode node = objectMapper.readTree(rawJson);
            if (!node.isObject()) {
                throw new BusinessRuleException("formatConfig must be a JSON object");
            }
            validatePositiveIntField(node, "rounds");
            validatePositiveIntField(node, "legs");
            validatePositiveIntField(node, "groupCount");
            validatePositiveIntField(node, "advancingPerGroup");
            validatePositiveIntField(node, "bestOf");
            if ("BEST_OF_SERIES".equals(formatType) && node.has("bestOf") && node.get("bestOf").asInt() % 2 == 0) {
                throw new BusinessRuleException("bestOf must be an odd positive integer for BEST_OF_SERIES");
            }
            return objectMapper.writeValueAsString(node);
        } catch (BusinessRuleException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Invalid JSON in formatConfig");
        }
    }

    private void validatePositiveIntField(JsonNode node, String field) {
        if (node.has(field) && !node.get(field).isNull()) {
            if (!node.get(field).isInt() || node.get(field).asInt() <= 0) {
                throw new BusinessRuleException(field + " in formatConfig must be a positive integer");
            }
        }
    }

    private void writeAuditLog(UUID actorUserId, String action, UUID resourceId) {
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, resource_id) VALUES (?, ?, 'COMPETITION_FORMAT', ?)",
                actorUserId, action, resourceId
        );
    }

    private CompetitionFormatResponse toResponse(CompetitionFormat cf) {
        return new CompetitionFormatResponse(
                cf.getId(),
                cf.getSportId(),
                cf.getCode(),
                cf.getName(),
                cf.getDescription(),
                cf.getFormatType(),
                cf.getFormatConfig(),
                cf.isActive(),
                cf.getCreatedAt(),
                cf.getUpdatedAt()
        );
    }
}
