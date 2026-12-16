package com.leaguenex.common;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.settings.SystemSettingsController;
import com.leaguenex.common.settings.SystemSettingsService;
import com.leaguenex.common.settings.SystemSettingsService.PutSettingRequest;
import com.leaguenex.common.settings.SystemSettingsService.SystemSettingResponse;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SystemSettingsController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class SystemSettingsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private SystemSettingsService settingsService;

    @Test
    void listSettingsRequiresIdentityManage() throws Exception {
        mockMvc.perform(get("/api/v1/settings"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void listSettingsForbiddenWithoutIdentityManage() throws Exception {
        mockMvc.perform(get("/api/v1/settings"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"IDENTITY_MANAGE"})
    void listAndPutSettingsSucceed() throws Exception {
        when(settingsService.listAll()).thenReturn(List.of());
        when(settingsService.put(any(), eq("platform.name"), any()))
                .thenReturn(new SystemSettingResponse("platform.name", "\"LEAGUENEX\"", null, UUID.randomUUID(), Instant.now()));

        mockMvc.perform(get("/api/v1/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());

        mockMvc.perform(put("/api/v1/settings/platform.name")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new PutSettingRequest("\"LEAGUENEX\"", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.key").value("platform.name"));
    }

    @Test
    @WithMockUser(authorities = {"IDENTITY_MANAGE"})
    void getMissingSettingReturns404() throws Exception {
        when(settingsService.get("unknown.key")).thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/settings/unknown.key"))
                .andExpect(status().isNotFound());
    }
}
