package com.leaguenex.common.settings;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.identity.application.ScopedAccessService;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SystemSettingsService {

    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z0-9._-]{2,120}$");

    private final SystemSettingRepository settingRepository;
    private final ScopedAccessService scopedAccessService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public SystemSettingsService(
            SystemSettingRepository settingRepository,
            ScopedAccessService scopedAccessService,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper
    ) {
        this.settingRepository = settingRepository;
        this.scopedAccessService = scopedAccessService;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public record PutSettingRequest(
            @NotBlank String value,
            String description
    ) {}

    public record SystemSettingResponse(
            String key,
            String value,
            String description,
            UUID updatedBy,
            Instant updatedAt
    ) {}

    @Transactional(readOnly = true)
    public List<SystemSettingResponse> listAll() {
        return settingRepository.findAll(Sort.by("key"))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Cacheable(value = "settings", key = "#key")
    @Transactional(readOnly = true)
    public SystemSettingResponse get(String key) {
        String normalized = normalizeKey(key);
        SystemSetting setting = settingRepository.findById(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Setting not found: " + normalized));
        return toResponse(setting);
    }

    @CacheEvict(value = "settings", key = "#key")
    @Transactional
    public SystemSettingResponse put(Authentication auth, String key, PutSettingRequest req) {
        String normalized = normalizeKey(key);
        String validJson = validateJson(req.value());
        UUID actorId = scopedAccessService.currentUserId(auth);

        SystemSetting setting = settingRepository.findByKeyForUpdate(normalized)
                .orElseGet(() -> {
                    SystemSetting s = new SystemSetting();
                    s.setKey(normalized);
                    return s;
                });
        setting.setValue(validJson);
        setting.setDescription(req.description());
        setting.setUpdatedBy(actorId);
        setting.setUpdatedAt(Instant.now());
        setting = settingRepository.save(setting);

        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, correlation_id) VALUES (?, 'SYSTEM_SETTING_UPSERTED', 'SYSTEM_SETTING', ?)",
                actorId, normalized
        );
        return toResponse(setting);
    }

    @CacheEvict(value = "settings", key = "#key")
    @Transactional
    public void delete(Authentication auth, String key) {
        String normalized = normalizeKey(key);
        SystemSetting setting = settingRepository.findByKeyForUpdate(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Setting not found: " + normalized));
        settingRepository.delete(setting);

        UUID actorId = scopedAccessService.currentUserId(auth);
        jdbcTemplate.update(
                "INSERT INTO audit_logs (actor_user_id, action, resource_type, correlation_id) VALUES (?, 'SYSTEM_SETTING_DELETED', 'SYSTEM_SETTING', ?)",
                actorId, normalized
        );
    }

    private String normalizeKey(String key) {
        String k = key != null ? key.trim().toLowerCase() : "";
        if (!KEY_PATTERN.matcher(k).matches()) {
            throw new BusinessRuleException("Invalid setting key format (allowed: a-z, 0-9, ., _, -): " + key);
        }
        return k;
    }

    private String validateJson(String raw) {
        try {
            return objectMapper.writeValueAsString(objectMapper.readTree(raw));
        } catch (Exception ex) {
            throw new BusinessRuleException("Setting value must be valid JSON");
        }
    }

    private SystemSettingResponse toResponse(SystemSetting s) {
        return new SystemSettingResponse(s.getKey(), s.getValue(), s.getDescription(), s.getUpdatedBy(), s.getUpdatedAt());
    }
}
