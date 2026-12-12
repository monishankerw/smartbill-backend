package com.smartbill.tenant.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartbill.common.dto.FieldErrorDetail;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.tenant.domain.Tenant;
import com.smartbill.tenant.domain.TenantSetting;
import com.smartbill.tenant.events.TenantEvents;
import com.smartbill.tenant.repository.TenantRepository;
import com.smartbill.tenant.repository.TenantSettingRepository;
import com.smartbill.tenant.web.dto.SettingsDtos;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tenant-wide settings behind {@code /api/v1/settings/{key}}, matching the client's
 * {@code AppSettings}. {@code businessProfile} is stored on the tenant itself (it drives the GST
 * state code); the other sections are stored as validated JSON, with defaults until first saved.
 */
@Service
public class SettingsService {

    public static final String BUSINESS_PROFILE = "businessProfile";
    private static final Map<String, Class<?>> SECTIONS = new LinkedHashMap<>();

    static {
        SECTIONS.put(BUSINESS_PROFILE, SettingsDtos.BusinessProfile.class);
        SECTIONS.put("invoice", SettingsDtos.InvoiceSettings.class);
        SECTIONS.put("tax", SettingsDtos.TaxSettings.class);
        SECTIONS.put("payment", SettingsDtos.PaymentSettings.class);
        SECTIONS.put("notifications", SettingsDtos.NotificationSettings.class);
    }

    private final TenantRepository tenants;
    private final TenantSettingRepository settings;
    private final TenantEventPublisher events;
    private final ObjectMapper objectMapper;
    private final Validator validator;

    public SettingsService(TenantRepository tenants, TenantSettingRepository settings, TenantEventPublisher events,
                           ObjectMapper objectMapper, Validator validator) {
        this.tenants = tenants;
        this.settings = settings;
        this.events = events;
        this.objectMapper = objectMapper;
        this.validator = validator;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAll() {
        Map<String, Object> all = new LinkedHashMap<>();
        for (String key : SECTIONS.keySet()) {
            all.put(key, get(key));
        }
        return all;
    }

    @Transactional(readOnly = true)
    public Object get(String key) {
        Class<?> type = sectionType(key);
        if (BUSINESS_PROFILE.equals(key)) {
            return profileOf(OnboardingService.currentTenant(tenants));
        }
        return settings.findByKey(key).<Object>map(stored -> read(stored.getValue(), type)).orElseGet(() -> defaults(key));
    }

    @Transactional
    public Object put(String key, JsonNode body) {
        Class<?> type = sectionType(key);
        Object value;
        try {
            value = objectMapper.treeToValue(body, type);
        } catch (Exception e) {
            throw new ValidationException("Settings '" + key + "' are not in the expected format");
        }
        validate(value);
        if (value instanceof SettingsDtos.BusinessProfile profile) {
            Tenant tenant = OnboardingService.currentTenant(tenants);
            tenant.updateProfile(profile.businessName().trim(), blank(profile.legalName()), blank(profile.gstin()),
                    blank(profile.pan()), profile.phone(), profile.email(), blank(profile.website()),
                    blank(profile.address()), blank(profile.city()), blank(profile.state()), blank(profile.pincode()),
                    blank(profile.logoDataUrl()));
            if (profile.state() != null && !profile.state().isBlank() && tenant.getStateCode() == null) {
                throw new ValidationException("state", "Unknown Indian state or union territory");
            }
            events.tenantProfile(tenant, TenantEvents.TENANT_PROFILE_UPDATED);
            return profileOf(tenant);
        }
        if (value instanceof SettingsDtos.PaymentSettings payment && !payment.enabledModes().contains(payment.defaultMode())) {
            throw new ValidationException("defaultMode", "Default mode must be one of the enabled modes");
        }
        String json = write(value);
        settings.findByKey(key).ifPresentOrElse(existing -> existing.setValue(json),
                () -> settings.save(new TenantSetting(key, json)));
        return value;
    }

    private void validate(Object value) {
        Set<ConstraintViolation<Object>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            List<FieldErrorDetail> errors = violations.stream()
                    .sorted(Comparator.comparing(v -> v.getPropertyPath().toString()))
                    .map(v -> new FieldErrorDetail(v.getPropertyPath().toString(), v.getMessage())).toList();
            throw new ValidationException("Settings validation failed", errors);
        }
    }

    private static Class<?> sectionType(String key) {
        Class<?> type = SECTIONS.get(key);
        if (type == null) {
            throw new ResourceNotFoundException("Unknown settings section '" + key + "'");
        }
        return type;
    }

    static SettingsDtos.BusinessProfile profileOf(Tenant t) {
        return new SettingsDtos.BusinessProfile(t.getBusinessName(), t.getLegalName(), t.getGstin(), t.getPan(),
                t.getPhone(), t.getEmail(), t.getWebsite(), t.getAddress(), t.getCity(), t.getState(), t.getStateCode(),
                t.getPincode(), t.getLogoDataUrl());
    }

    static Object defaults(String key) {
        return switch (key) {
            case "invoice" -> new SettingsDtos.InvoiceSettings("INV", "POS", 1, 15, true, true, "",
                    "Thank you for your business!", "A4");
            case "tax" -> new SettingsDtos.TaxSettings(true, true, new BigDecimal("18"), "INTRA_STATE", false);
            case "payment" -> new SettingsDtos.PaymentSettings(List.of("CASH", "UPI", "CARD"), "CASH", null, null, null,
                    null, null);
            case "notifications" -> new SettingsDtos.NotificationSettings(true, false, true, 3, false, false);
            default -> throw new IllegalArgumentException(key);
        };
    }

    private Object read(String json, Class<?> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalStateException("Stored settings are unreadable", e);
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Settings are not serialisable", e);
        }
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
