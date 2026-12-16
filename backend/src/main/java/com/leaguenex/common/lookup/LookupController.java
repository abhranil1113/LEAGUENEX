package com.leaguenex.common.lookup;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.lookup.LookupDtos.CountryResponse;
import com.leaguenex.common.lookup.LookupDtos.EnumLookupResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/lookups")
@Tag(name = "Lookups", description = "Public reference data and domain enum lookups")
public class LookupController {

    private final LookupService lookupService;

    public LookupController(LookupService lookupService) {
        this.lookupService = lookupService;
    }

    @GetMapping("/enums/{enumType}")
    @SecurityRequirements
    @Operation(summary = "Get enum values", description = "Returns valid domain enum values for a supported enumType (e.g. status, transfer_type, result_type, stage_type)")
    public ApiResponse<EnumLookupResponse> getEnumValues(@PathVariable String enumType) {
        return ApiResponse.ok(lookupService.getEnumValues(enumType));
    }

    @GetMapping("/countries")
    @SecurityRequirements
    @Operation(summary = "List ISO-2 countries", description = "Returns ISO 3166-1 alpha-2 country codes and English display names")
    public ApiResponse<List<CountryResponse>> getCountries() {
        return ApiResponse.ok(lookupService.getCountries());
    }
}
