package com.smartbill.inventory.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Requests and responses of {@code /api/v1/inventory/**} and the internal inventory API. */
public final class InventoryDtos {

    public static final String UUID = "^[0-9a-fA-F-]{36}$";
    public static final String BATCH = "^[A-Za-z0-9._/-]{1,50}$";

    private InventoryDtos() {
    }

    /** A line that adds stock (opening stock, stock-in, purchase receipt). */
    public record ReceiptLine(
            @NotBlank @Pattern(regexp = UUID) String productId,
            @NotNull @DecimalMin(value = "0.001") @Digits(integer = 11, fraction = 3) BigDecimal quantity,
            @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal unitCost,
            @Pattern(regexp = BATCH) String batchNo,
            LocalDate expiryDate) {
    }

    /** A line that removes stock; {@code batchNo} picks a batch, otherwise FEFO. */
    public record IssueLine(
            @NotBlank @Pattern(regexp = UUID) String productId,
            @NotNull @DecimalMin(value = "0.001") @Digits(integer = 11, fraction = 3) BigDecimal quantity,
            @Pattern(regexp = BATCH) String batchNo) {
    }

    public record OpeningStockRequest(@NotBlank @Pattern(regexp = UUID) String shopId,
                                      @NotEmpty @Size(max = 500) List<@Valid ReceiptLine> items) {
    }

    public record StockInRequest(@NotBlank @Pattern(regexp = UUID) String shopId,
                                 @NotEmpty @Size(max = 500) List<@Valid ReceiptLine> items,
                                 @Size(max = 100) String reference,
                                 @Size(max = 500) String note) {
    }

    public record StockOutRequest(@NotBlank @Pattern(regexp = UUID) String shopId,
                                  @NotEmpty @Size(max = 500) List<@Valid IssueLine> items,
                                  @NotBlank @Pattern(regexp = "SALE_OFFLINE|INTERNAL_USE|SAMPLE|RETURN_TO_SUPPLIER|OTHER") String reason,
                                  @Size(max = 500) String note) {
    }

    /** Exactly one of {@code countedQuantity} (physical count) or {@code quantityChange} (signed). */
    public record AdjustmentLine(
            @NotBlank @Pattern(regexp = UUID) String productId,
            @DecimalMin("0") @Digits(integer = 11, fraction = 3) BigDecimal countedQuantity,
            @Digits(integer = 11, fraction = 3) BigDecimal quantityChange,
            @Pattern(regexp = BATCH) String batchNo,
            LocalDate expiryDate) {
    }

    public record AdjustmentRequest(@NotBlank @Pattern(regexp = UUID) String shopId,
                                    @NotEmpty @Size(max = 500) List<@Valid AdjustmentLine> items,
                                    @NotBlank @Pattern(regexp = "COUNT_CORRECTION|FOUND|THEFT|LOSS|OTHER") String reason,
                                    @Size(max = 500) String note) {
    }

    public record DamageRequest(@NotBlank @Pattern(regexp = UUID) String shopId,
                                @NotBlank @Pattern(regexp = UUID) String productId,
                                @NotNull @DecimalMin(value = "0.001") @Digits(integer = 11, fraction = 3) BigDecimal quantity,
                                @Pattern(regexp = BATCH) String batchNo,
                                @NotBlank @Pattern(regexp = "BROKEN|SPOILED|EXPIRED|PEST|WATER|OTHER") String reason,
                                @Size(max = 500) String note) {
    }

    public record TransferLine(@NotBlank @Pattern(regexp = UUID) String productId,
                               @NotNull @DecimalMin(value = "0.001") @Digits(integer = 11, fraction = 3) BigDecimal quantity) {
    }

    public record TransferRequest(@NotBlank @Pattern(regexp = UUID) String fromShopId,
                                  @NotBlank @Pattern(regexp = UUID) String toShopId,
                                  @NotEmpty @Size(max = 200) List<@Valid TransferLine> items,
                                  @Size(max = 500) String note) {
    }

    /** Optional: received quantities when less than dispatched arrived. */
    public record ReceiveRequest(List<@Valid TransferLine> items, @Size(max = 500) String note) {
    }

    public record CancelRequest(@Size(max = 255) String reason) {
    }

    public record ReserveRequest(@NotBlank @Pattern(regexp = "^[A-Za-z0-9._:-]{1,100}$") String reservationKey,
                                 @NotBlank @Pattern(regexp = UUID) String shopId,
                                 @NotEmpty @Size(max = 200) List<@Valid TransferLine> items,
                                 @Min(30) @Max(86_400) Integer ttlSeconds) {
    }

    public record ReservationActionRequest(@NotBlank @Pattern(regexp = UUID) String reservationId,
                                           @Size(max = 255) String reason) {
    }

    public record PurchaseStockInRequest(@NotBlank @Pattern(regexp = UUID) String shopId,
                                         @NotBlank @Size(max = 100) String purchaseId,
                                         @NotEmpty @Size(max = 500) List<@Valid ReceiptLine> items) {
    }

    public record StockResponse(String shopId, String productId, String sku, String productName, String unitCode,
                                BigDecimal onHand, BigDecimal reserved, BigDecimal available, BigDecimal reorderLevel,
                                boolean lowStock, BigDecimal avgCost, BigDecimal stockValue, Instant lastMovementAt) {
    }

    public record ProductStockResponse(String productId, String sku, String productName, String unitCode,
                                       BigDecimal totalOnHand, BigDecimal totalAvailable, List<StockResponse> shops) {
    }

    public record MovementResponse(String id, String shopId, String productId, String type, BigDecimal quantityChange,
                                   BigDecimal balanceAfter, String batchNo, LocalDate expiryDate, BigDecimal unitCost,
                                   String referenceType, String referenceId, String reason, String note,
                                   String performedBy, Instant occurredAt) {
    }

    public record OperationResponse(List<MovementResponse> movements, List<StockResponse> stock) {
    }

    public record BatchResponse(String shopId, String productId, String sku, String productName, String batchNo,
                                LocalDate expiryDate, Long daysToExpiry, BigDecimal quantity) {
    }

    public record LineResponse(String productId, BigDecimal quantity, BigDecimal receivedQuantity) {
    }

    public record TransferResponse(String id, String fromShopId, String toShopId, String status, String note,
                                   List<LineResponse> items, Instant dispatchedAt, Instant receivedAt,
                                   Instant cancelledAt, String cancelReason, Instant createdAt) {
    }

    public record ReservationResponse(String id, String reservationKey, String shopId, String status,
                                      List<LineResponse> items, Instant expiresAt, Instant closedAt, String closeReason) {
    }
}
