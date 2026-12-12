package com.smartbill.tenant.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Settings sections owned by the tenant service ({@code /api/v1/settings/business|invoice|tax}).
 * Payment and notification settings belong to the payment and notification services.
 */
public final class SettingsDtos {

    private SettingsDtos() {
    }

    public record BusinessProfile(
            @NotBlank @Size(max = 150) String businessName,
            @Size(max = 150) String legalName,
            @Pattern(regexp = "^$|^\\d{2}[A-Z]{5}\\d{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "must be a valid GSTIN") String gstin,
            @Pattern(regexp = "^$|^[A-Z]{5}\\d{4}[A-Z]$", message = "must be a valid PAN") String pan,
            @NotBlank @Size(max = 20) String phone,
            @NotBlank @Email @Size(max = 254) String email,
            @Size(max = 255) String website,
            @Size(max = 500) String address,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            String stateCode,
            @Pattern(regexp = "^$|^[1-9]\\d{5}$", message = "must be a 6-digit PIN code") String pincode,
            @Size(max = 350_000, message = "logo must be under about 256 KB")
            @Pattern(regexp = "^$|^data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+$",
                    message = "must be a PNG, JPEG or WebP data URL") String logoDataUrl) {
    }

    public record InvoiceSettings(
            @NotBlank @Pattern(regexp = "^[A-Z0-9/-]{1,10}$", message = "use up to 10 of A-Z, 0-9, / or -") String invoicePrefix,
            @NotBlank @Pattern(regexp = "^[A-Z0-9/-]{1,10}$", message = "use up to 10 of A-Z, 0-9, / or -") String posPrefix,
            @Min(1) long nextNumber,
            @Min(0) @Max(365) int dueDays,
            boolean showHsn,
            boolean showLogo,
            @Size(max = 2000) String terms,
            @Size(max = 500) String footerNote,
            @NotBlank @Pattern(regexp = "A4|A5|THERMAL_80") String paperSize) {
    }

    public record TaxSettings(
            boolean gstRegistered,
            boolean pricesIncludeTax,
            @NotNull @DecimalMin("0") @DecimalMax("28") BigDecimal defaultTaxRate,
            @NotBlank @Pattern(regexp = "INTRA_STATE|INTER_STATE") String defaultSupply,
            boolean enableCess) {
    }

}
