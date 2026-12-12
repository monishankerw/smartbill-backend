package com.smartbill.tenant.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.smartbill.tenant.domain.Shop;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Shop requests and responses; field names match the web client's {@code Shop}. */
public final class ShopDtos {

    private ShopDtos() {
    }

    public record ShopRequest(
            @NotBlank @Size(max = 150) String name,
            @Pattern(regexp = "^$|^[A-Z0-9-]{2,20}$", message = "use 2-20 of A-Z, 0-9 or -") String code,
            @Pattern(regexp = "^$|^\\d{2}[A-Z]{5}\\d{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "must be a valid GSTIN") String gstin,
            @Size(max = 20) String phone,
            @Email @Size(max = 254) String email,
            @Size(max = 500) String address,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            @Pattern(regexp = "^$|^[1-9]\\d{5}$", message = "must be a 6-digit PIN code") String pincode,
            @Size(max = 120) String managerName) {
    }

    /** {@code PATCH /shops/{id}/status}. */
    public record ShopStatusRequest(@jakarta.validation.constraints.NotBlank
                                    @Pattern(regexp = "ACTIVE|INACTIVE") String status) {
    }

    /** {@code GET /shops/{id}/profile}: what an invoice or receipt prints for this shop. */
    public record ShopProfile(
            String shopId,
            String tenantId,
            String shopName,
            String shopCode,
            String businessName,
            String legalName,
            String gstin,
            String pan,
            String phone,
            String email,
            String address,
            String city,
            String state,
            String stateCode,
            String pincode,
            String logoDataUrl,
            @JsonProperty("isPrimary") boolean isPrimary,
            boolean active) {
    }

    public record ShopResponse(
            String id,
            String name,
            String code,
            String gstin,
            String phone,
            String email,
            String address,
            String city,
            String state,
            String stateCode,
            String pincode,
            String managerName,
            @JsonProperty("isPrimary") boolean isPrimary,
            boolean active,
            String tenantId,
            Instant createdAt,
            Instant updatedAt) {

        public static ShopResponse from(Shop shop) {
            return new ShopResponse(shop.getId().toString(), shop.getName(), shop.getCode(), shop.getGstin(),
                    shop.getPhone(), shop.getEmail(), shop.getAddress(), shop.getCity(), shop.getState(),
                    shop.getStateCode(), shop.getPincode(), shop.getManagerName(), shop.isPrimary(), shop.isActive(),
                    shop.getTenantId(), shop.getCreatedAt(), shop.getUpdatedAt());
        }
    }
}
