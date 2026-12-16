package com.leaguenex.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.settings.SystemSetting;
import com.leaguenex.common.settings.SystemSettingRepository;
import com.leaguenex.common.settings.SystemSettingsService;
import com.leaguenex.common.settings.SystemSettingsService.PutSettingRequest;
import com.leaguenex.common.settings.SystemSettingsService.SystemSettingResponse;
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
class SystemSettingsServiceTest {

    @Mock
    private SystemSettingRepository settingRepository;

    @Mock
    private ScopedAccessService scopedAccessService;

    @Mock
    private JdbcTemplate jdbcTemplate;

    private SystemSettingsService settingsService;
    private Authentication auth;
    private UUID userId;

    @BeforeEach
    void setUp() {
        settingsService = new SystemSettingsService(settingRepository, scopedAccessService, jdbcTemplate, new ObjectMapper());
        userId = UUID.randomUUID();
        auth = new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void putSettingUpsertsValidJson() {
        when(scopedAccessService.currentUserId(auth)).thenReturn(userId);
        when(settingRepository.findByKeyForUpdate("match.grace_hours")).thenReturn(Optional.empty());
        when(settingRepository.save(any(SystemSetting.class))).thenAnswer(inv -> inv.getArgument(0));

        SystemSettingResponse res = settingsService.put(
                auth, "match.grace_hours", new PutSettingRequest("{\"hours\": 24}", "Unverify window"));

        assertThat(res.key()).isEqualTo("match.grace_hours");
        assertThat(res.value()).isEqualTo("{\"hours\":24}");
    }

    @Test
    void putSettingRejectsInvalidJson() {
        assertThatThrownBy(() -> settingsService.put(auth, "match.grace_hours", new PutSettingRequest("{bad-json", null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void getSettingRejectsInvalidKey() {
        assertThatThrownBy(() -> settingsService.get("bad key!"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void deleteMissingSettingThrowsNotFound() {
        when(settingRepository.findByKeyForUpdate("missing.key")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> settingsService.delete(auth, "missing.key"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
