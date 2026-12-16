package com.leaguenex.athlete.api;

import com.leaguenex.athlete.application.AthleteService;
import com.leaguenex.athlete.dto.AthleteDtos.AthleteResponse;
import com.leaguenex.athlete.dto.AthleteDtos.SelfUpdateAthleteRequest;
import com.leaguenex.common.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/athlete")
@Tag(name = "Athlete Self-Service", description = "Self-service endpoints for authenticated users linked to an athlete profile")
public class AthleteSelfServiceController {

    private final AthleteService athleteService;

    public AthleteSelfServiceController(AthleteService athleteService) {
        this.athleteService = athleteService;
    }

    @GetMapping
    @Operation(summary = "Get my athlete profile", description = "Resolves the linked athlete profile for the current user")
    public ApiResponse<AthleteResponse> getMe(Authentication auth) {
        return ApiResponse.ok(athleteService.getSelf(auth));
    }

    @PutMapping
    @Operation(summary = "Update my athlete profile", description = "Updates displayName, phoneNumber, and profileImageUrl for the current user's linked athlete")
    public ApiResponse<AthleteResponse> updateMe(
            Authentication auth,
            @Valid @RequestBody SelfUpdateAthleteRequest req
    ) {
        return ApiResponse.ok(athleteService.updateSelf(auth, req));
    }

    @GetMapping("/statistics")
    @Operation(summary = "Get my athlete statistics", description = "Returns competition statistics for the current user's linked athlete")
    public ApiResponse<List<Map<String, Object>>> getMyStatistics(Authentication auth) {
        return ApiResponse.ok(athleteService.getSelfStatistics(auth));
    }

    @GetMapping("/contracts")
    @Operation(summary = "Get my athlete contracts", description = "Returns contracts for the current user's linked athlete")
    public ApiResponse<List<Map<String, Object>>> getMyContracts(Authentication auth) {
        return ApiResponse.ok(athleteService.getSelfContracts(auth));
    }
}
