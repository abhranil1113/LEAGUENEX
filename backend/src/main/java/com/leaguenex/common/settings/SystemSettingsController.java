package com.leaguenex.common.settings;

import com.leaguenex.common.api.ApiResponse;
import com.leaguenex.common.settings.SystemSettingsService.PutSettingRequest;
import com.leaguenex.common.settings.SystemSettingsService.SystemSettingResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/settings")
@PreAuthorize("hasAuthority('IDENTITY_MANAGE')")
@Tag(name = "System Settings", description = "Platform-wide configuration settings management")
public class SystemSettingsController {

    private final SystemSettingsService settingsService;

    public SystemSettingsController(SystemSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    @Operation(summary = "List system settings", description = "Lists all system_settings ordered by key")
    public ApiResponse<List<SystemSettingResponse>> list() {
        return ApiResponse.ok(settingsService.listAll());
    }

    @GetMapping("/{key}")
    @Operation(summary = "Get system setting", description = "Retrieves a system setting by key (cached)")
    public ApiResponse<SystemSettingResponse> get(@PathVariable String key) {
        return ApiResponse.ok(settingsService.get(key));
    }

    @PutMapping("/{key}")
    @Operation(summary = "Upsert system setting", description = "Creates or updates a JSON-validated system setting with audit logging")
    public ApiResponse<SystemSettingResponse> put(
            Authentication auth,
            @PathVariable String key,
            @Valid @RequestBody PutSettingRequest req
    ) {
        return ApiResponse.ok(settingsService.put(auth, key, req));
    }

    @DeleteMapping("/{key}")
    @Operation(summary = "Delete system setting", description = "Deletes a system setting by key with audit logging")
    public ApiResponse<Void> delete(Authentication auth, @PathVariable String key) {
        settingsService.delete(auth, key);
        return ApiResponse.okMessage("Setting deleted");
    }
}
