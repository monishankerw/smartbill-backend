package com.smartbill.tenant.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartbill.common.dto.ApiResponse;
import com.smartbill.tenant.service.SettingsService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET|PUT /api/v1/settings/{business|invoice|tax}}. The gateway routes only these three keys
 * here; {@code /settings/payment} and {@code /settings/notifications} go to their own services.
 */
@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {

    private final SettingsService settings;

    public SettingsController(SettingsService settings) {
        this.settings = settings;
    }

    @GetMapping("/{key:business|invoice|tax}")
    public ApiResponse<Object> get(@PathVariable String key) {
        return ApiResponse.success(settings.get(key));
    }

    @PutMapping("/{key:business|invoice|tax}")
    @PreAuthorize("hasAuthority('settings:manage')")
    public ApiResponse<Object> put(@PathVariable String key, @RequestBody JsonNode body) {
        return ApiResponse.success(settings.put(key, body), "Settings saved");
    }
}
