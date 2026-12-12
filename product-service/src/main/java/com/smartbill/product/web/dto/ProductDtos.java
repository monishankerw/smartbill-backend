package com.smartbill.product.web.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Requests and responses of {@code /api/v1/products}, categories, brands and units. */
public final class ProductDtos {

    public static final String UUID_PATTERN = "^$|^[0-9a-fA-F-]{36}$";

    private ProductDtos() {
    }

    /** Create and replace ({@code PUT}); on update {@code sku} must be blank or unchanged. */
    public record ProductRequest(
            @NotBlank @Size(max = 200) String name,
            @Pattern(regexp = "^$|^[A-Za-z0-9._/-]{1,64}$", message = "use up to 64 of A-Z, 0-9, . _ / -") String sku,
            @Pattern(regexp = "^$|^[0-9A-Za-z-]{4,64}$", message = "must be 4-64 letters, digits or -") String barcode,
            @Size(max = 1000) String description,
            @Pattern(regexp = UUID_PATTERN) String categoryId,
            @Pattern(regexp = UUID_PATTERN) String brandId,
            @NotBlank @Pattern(regexp = UUID_PATTERN) String unitId,
            @Pattern(regexp = "^$|^(\\d{4}|\\d{6}|\\d{8})$", message = "must be a 4, 6 or 8 digit HSN/SAC code") String hsnCode,
            @NotNull @DecimalMin("0") @Digits(integer = 3, fraction = 2) BigDecimal gstRate,
            @DecimalMin("0") @Digits(integer = 3, fraction = 2) BigDecimal cessRate,
            @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal mrp,
            @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal purchasePrice,
            @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal sellingPrice,
            Boolean priceIncludesTax,
            Boolean trackInventory,
            @DecimalMin("0") @Digits(integer = 9, fraction = 3) BigDecimal reorderLevel) {
    }

    public record StatusRequest(@NotBlank @Pattern(regexp = "ACTIVE|INACTIVE|ARCHIVED") String status) {
    }

    public record ImageResponse(String id, String fileName, String contentType, long sizeBytes, String url) {
    }

    public record ProductResponse(
            String id,
            String name,
            String sku,
            String barcode,
            String description,
            String categoryId,
            String categoryName,
            String brandId,
            String brandName,
            String unitId,
            String unitCode,
            boolean allowDecimalQuantity,
            String hsnCode,
            BigDecimal gstRate,
            BigDecimal cessRate,
            BigDecimal mrp,
            BigDecimal purchasePrice,
            BigDecimal sellingPrice,
            boolean priceIncludesTax,
            /** Selling price before GST and cess, as an invoice line shows it. */
            BigDecimal taxableUnitPrice,
            boolean trackInventory,
            BigDecimal reorderLevel,
            String status,
            List<ImageResponse> images,
            Instant createdAt,
            Instant updatedAt) {
    }

    /** Full state of a product, used in events and by internal callers (billing price snapshots). */
    public record ProductSnapshot(
            String productId,
            String tenantId,
            String name,
            String sku,
            String barcode,
            String hsnCode,
            BigDecimal gstRate,
            BigDecimal cessRate,
            BigDecimal mrp,
            BigDecimal purchasePrice,
            BigDecimal sellingPrice,
            boolean priceIncludesTax,
            BigDecimal taxableUnitPrice,
            String unitId,
            String unitCode,
            boolean allowDecimalQuantity,
            boolean trackInventory,
            BigDecimal reorderLevel,
            String categoryId,
            String brandId,
            String status,
            Instant changedAt) {
    }

    public record BatchRequest(@NotNull @Size(min = 1, max = 200) List<@NotBlank String> ids) {
    }

    public record BatchResponse(List<ProductSnapshot> products, List<String> missing) {
    }

    public record ImportError(int row, String field, String message) {
    }

    public record ImportReport(boolean dryRun, int rows, int created, int updated, int failed, List<ImportError> errors) {
    }

    public record CategoryRequest(
            @NotBlank @Size(max = 100) String name,
            @Pattern(regexp = UUID_PATTERN) String parentId,
            @Size(max = 500) String description) {
    }

    public record CategoryResponse(String id, String name, String parentId, String description, String status,
                                   int depth, Instant createdAt, Instant updatedAt) {
    }

    public record BrandRequest(@NotBlank @Size(max = 100) String name, @Size(max = 500) String description) {
    }

    public record BrandResponse(String id, String name, String description, String status, Instant createdAt,
                                Instant updatedAt) {
    }

    public record UnitRequest(
            @NotBlank @Pattern(regexp = "^[A-Za-z]{1,10}$", message = "1-10 letters") String code,
            @NotBlank @Size(max = 50) String name,
            Boolean allowDecimal) {
    }

    public record UnitResponse(String id, String code, String name, boolean allowDecimal, String status,
                               Instant createdAt, Instant updatedAt) {
    }
}
