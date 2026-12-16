package com.leaguenex.venue;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.leaguenex.common.api.PageResponse;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.exception.UnauthorizedOperationException;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import com.leaguenex.venue.api.VenueController;
import com.leaguenex.venue.application.VenueService;
import com.leaguenex.venue.dto.VenueDtos.AvailabilityRequest;
import com.leaguenex.venue.dto.VenueDtos.AvailabilityResponse;
import com.leaguenex.venue.dto.VenueDtos.VenueRequest;
import com.leaguenex.venue.dto.VenueDtos.VenueResponse;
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

@WebMvcTest(VenueController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class VenueControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private VenueService venueService;

    @Test
    void listVenuesRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/venues"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void createVenueForbiddenWithoutFixtureManagePermission() throws Exception {
        VenueRequest req = new VenueRequest(
                UUID.randomUUID(), "Stadium", "STADIUM", null, null, "Delhi", null, null, "IN",
                "Asia/Kolkata", null, null, 20000);

        mockMvc.perform(post("/api/v1/venues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"FIXTURE_MANAGE"})
    void createVenueRejectsInvalidCountryCode() throws Exception {
        VenueRequest req = new VenueRequest(
                UUID.randomUUID(), "Stadium", "STADIUM", null, null, "Delhi", null, null, "IND",
                "Asia/Kolkata", null, null, 20000);

        mockMvc.perform(post("/api/v1/venues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.countryCode").exists());
    }

    @Test
    @WithMockUser(authorities = {"FIXTURE_MANAGE"})
    void createVenueSucceeds() throws Exception {
        UUID venueId = UUID.randomUUID();
        VenueResponse res = new VenueResponse(
                venueId, UUID.randomUUID(), "Eden Gardens", "STADIUM", null, null, "Kolkata",
                null, null, "IN", "Asia/Kolkata", null, null, 66000, "ACTIVE", Instant.now(), Instant.now());
        when(venueService.create(any(), any())).thenReturn(res);

        VenueRequest req = new VenueRequest(
                res.organizationId(), "Eden Gardens", "STADIUM", null, null, "Kolkata", null, null, "IN",
                "Asia/Kolkata", null, null, 66000);

        mockMvc.perform(post("/api/v1/venues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.name").value("Eden Gardens"));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void listVenuesReturnsPaginatedResponse() throws Exception {
        when(venueService.list(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true));

        mockMvc.perform(get("/api/v1/venues"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(0));
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void getVenueReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(venueService.get(any(), eq(id))).thenThrow(new ResourceNotFoundException("Not found"));

        mockMvc.perform(get("/api/v1/venues/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(authorities = {"LEAGUE_READ"})
    void getVenueReturns403OnCrossOrgAccess() throws Exception {
        UUID id = UUID.randomUUID();
        when(venueService.get(any(), eq(id))).thenThrow(new UnauthorizedOperationException("Forbidden"));

        mockMvc.perform(get("/api/v1/venues/{id}", id))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(authorities = {"FIXTURE_MANAGE"})
    void createAvailabilitySucceeds() throws Exception {
        UUID venueId = UUID.randomUUID();
        Instant start = Instant.now();
        Instant end = start.plusSeconds(7200);
        AvailabilityResponse res = new AvailabilityResponse(
                UUID.randomUUID(), venueId, start, end, "BLOCKED", "Maintenance", Instant.now());
        when(venueService.createAvailability(any(), eq(venueId), any())).thenReturn(res);

        mockMvc.perform(post("/api/v1/venues/{id}/availability", venueId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AvailabilityRequest(start, end, "BLOCKED", "Maintenance"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.availabilityStatus").value("BLOCKED"));
    }
}
