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

import java.util.Map;

/** {@code GET|PUT /api/v1/settings/{key}}: businessProfile, invoice, tax, payment, notifications. */
@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {

    private final SettingsService settings;

    public SettingsController(SettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    public ApiResponse<Map<String, Object>> all() {
        return ApiResponse.success(settings.getAll());
    }

    @GetMapping("/{key}")
    public ApiResponse<Object> get(@PathVariable String key) {
        return ApiResponse.success(settings.get(key));
    }

    @PutMapping("/{key}")
    @PreAuthorize("hasAuthority('settings:manage')")
    public ApiResponse<Object> put(@PathVariable String key, @RequestBody JsonNode body) {
        return ApiResponse.success(settings.put(key, body), "Settings saved");
    }
}
