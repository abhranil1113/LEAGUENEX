package com.leaguenex.common;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.lookup.LookupController;
import com.leaguenex.common.lookup.LookupDtos.CountryResponse;
import com.leaguenex.common.lookup.LookupDtos.EnumLookupResponse;
import com.leaguenex.common.lookup.LookupDtos.EnumValueResponse;
import com.leaguenex.common.lookup.LookupService;
import com.leaguenex.config.SecurityConfig;
import com.leaguenex.identity.infrastructure.JwtAuthenticationFilter;
import com.leaguenex.identity.infrastructure.JwtService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(LookupController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class})
class LookupControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LookupService lookupService;

    @Test
    void getEnumValuesIsPublicAndReturns200() throws Exception {
        when(lookupService.getEnumValues("stage_type")).thenReturn(new EnumLookupResponse(
                "stage_type",
                List.of(new EnumValueResponse("LEAGUE", "League"), new EnumValueResponse("GROUP", "Group"))
        ));

        mockMvc.perform(get("/api/v1/lookups/enums/stage_type"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enumType").value("stage_type"))
                .andExpect(jsonPath("$.data.values[0].code").value("LEAGUE"));
    }

    @Test
    void getUnsupportedEnumReturns404() throws Exception {
        when(lookupService.getEnumValues("unknown_enum"))
                .thenThrow(new ResourceNotFoundException("Unsupported enum type: unknown_enum"));

        mockMvc.perform(get("/api/v1/lookups/enums/unknown_enum"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getCountriesIsPublicAndReturns200() throws Exception {
        when(lookupService.getCountries()).thenReturn(List.of(
                new CountryResponse("IN", "India"),
                new CountryResponse("US", "United States")
        ));

        mockMvc.perform(get("/api/v1/lookups/countries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("IN"))
                .andExpect(jsonPath("$.data[1].code").value("US"));
    }
}
