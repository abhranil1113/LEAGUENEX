package com.leaguenex.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.leaguenex.common.lookup.LookupController;
import com.leaguenex.common.lookup.LookupService;
import com.leaguenex.common.settings.SystemSettingsController;
import com.leaguenex.common.settings.SystemSettingsService;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({SystemSettingsController.class, LookupController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class SecurityHardeningTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private SystemSettingsService settingsService;

    @MockitoBean
    private LookupService lookupService;

    @Test
    void invalidBearerTokenReturns401Unauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer malformed.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void validJwtWithoutRequiredAuthorityReturns403Forbidden() throws Exception {
        String token = jwtService.generateAccessToken(
                UUID.randomUUID(), "user@leaguenex.local", List.of("ATHLETE"), List.of("ATHLETE_READ"));

        mockMvc.perform(get("/api/v1/settings")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void publicLookupDoesNotRequireJwt() throws Exception {
        mockMvc.perform(get("/api/v1/lookups/countries"))
                .andExpect(status().isOk());
    }

    @Test
    void staleBearerTokenOnPublicLookupIsIgnoredNotRejected() throws Exception {
        mockMvc.perform(get("/api/v1/lookups/countries")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer expired.or.stale.token"))
                .andExpect(status().isOk());
    }
}
