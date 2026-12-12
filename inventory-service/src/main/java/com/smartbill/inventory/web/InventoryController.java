package com.smartbill.inventory.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.common.idempotency.IdempotencyService;
import com.smartbill.inventory.service.InventoryService;
import com.smartbill.inventory.service.TransferService;
import com.smartbill.inventory.web.dto.InventoryDtos;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * {@code /api/v1/inventory}: the 19 inventory endpoints of the API catalog. Stock-changing POSTs
 * require an {@code Idempotency-Key}; a retry with the same key and body replays the first result
 * (header {@code Idempotent-Replayed: true}). Transfer actions are idempotent by state.
 */
@RestController
@RequestMapping("/api/v1/inventory")
public class InventoryController {

    private final InventoryService inventory;
    private final TransferService transfers;
    private final IdempotencyService idempotency;

    public InventoryController(InventoryService inventory, TransferService transfers, IdempotencyService idempotency) {
        this.inventory = inventory;
        this.transfers = transfers;
        this.idempotency = idempotency;
    }

    @GetMapping("/stock")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<PaginatedResponse<InventoryDtos.StockResponse>> stock(
            @RequestParam(required = false) UUID shopId, @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(inventory.stock(shopId, q, page, size));
    }

    @GetMapping("/stock/{productId}")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<InventoryDtos.ProductStockResponse> productStock(@PathVariable UUID productId,
                                                                       @RequestParam(required = false) UUID shopId) {
        return ApiResponse.success(inventory.productStock(productId, shopId));
    }

    @PostMapping("/opening-stock")
    @PreAuthorize("hasAuthority('inventory:write')")
    public ResponseEntity<ApiResponse<InventoryDtos.OperationResponse>> openingStock(
            @RequestHeader(value = IdempotencyService.HEADER, required = false) String key,
            @Valid @RequestBody InventoryDtos.OpeningStockRequest request) {
        return idempotent(key, "inventory.opening-stock", request, HttpStatus.CREATED, "Opening stock recorded",
                () -> inventory.openingStock(request));
    }

    @PostMapping("/stock-in")
    @PreAuthorize("hasAuthority('inventory:write')")
    public ResponseEntity<ApiResponse<InventoryDtos.OperationResponse>> stockIn(
            @RequestHeader(value = IdempotencyService.HEADER, required = false) String key,
            @Valid @RequestBody InventoryDtos.StockInRequest request) {
        return idempotent(key, "inventory.stock-in", request, HttpStatus.CREATED, "Stock added",
                () -> inventory.stockIn(request));
    }

    @PostMapping("/stock-out")
    @PreAuthorize("hasAuthority('inventory:write')")
    public ResponseEntity<ApiResponse<InventoryDtos.OperationResponse>> stockOut(
            @RequestHeader(value = IdempotencyService.HEADER, required = false) String key,
            @Valid @RequestBody InventoryDtos.StockOutRequest request) {
        return idempotent(key, "inventory.stock-out", request, HttpStatus.CREATED, "Stock removed",
                () -> inventory.stockOut(request));
    }

    @PostMapping("/adjustments")
    @PreAuthorize("hasAuthority('inventory:write')")
    public ResponseEntity<ApiResponse<InventoryDtos.OperationResponse>> adjust(
            @RequestHeader(value = IdempotencyService.HEADER, required = false) String key,
            @Valid @RequestBody InventoryDtos.AdjustmentRequest request) {
        return idempotent(key, "inventory.adjustments", request, HttpStatus.CREATED, "Stock adjusted",
                () -> inventory.adjust(request));
    }

    @PostMapping("/transfers")
    @PreAuthorize("hasAuthority('inventory:write')")
    public ResponseEntity<ApiResponse<InventoryDtos.TransferResponse>> createTransfer(
            @RequestHeader(value = IdempotencyService.HEADER, required = false) String key,
            @Valid @RequestBody InventoryDtos.TransferRequest request) {
        return idempotent(key, "inventory.transfers", request, HttpStatus.CREATED, "Transfer created",
                () -> transfers.create(request));
    }

    @GetMapping("/transfers")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<PaginatedResponse<InventoryDtos.TransferResponse>> transfers(
            @RequestParam(required = false) UUID shopId, @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(transfers.list(shopId, status, page, size));
    }

    @GetMapping("/transfers/{id}")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<InventoryDtos.TransferResponse> transfer(@PathVariable UUID id) {
        return ApiResponse.success(transfers.get(id));
    }

    @PostMapping("/transfers/{id}/dispatch")
    @PreAuthorize("hasAuthority('inventory:write')")
    public ApiResponse<InventoryDtos.TransferResponse> dispatch(@PathVariable UUID id) {
        return ApiResponse.success(transfers.dispatch(id), "Transfer dispatched");
    }

    @PostMapping("/transfers/{id}/receive")
    @PreAuthorize("hasAuthority('inventory:write')")
    public ApiResponse<InventoryDtos.TransferResponse> receive(@PathVariable UUID id,
                                                               @Valid @RequestBody(required = false) InventoryDtos.ReceiveRequest request) {
        return ApiResponse.success(transfers.receive(id, request), "Transfer received");
    }

    @PostMapping("/transfers/{id}/cancel")
    @PreAuthorize("hasAuthority('inventory:write')")
    public ApiResponse<InventoryDtos.TransferResponse> cancel(@PathVariable UUID id,
                                                              @Valid @RequestBody(required = false) InventoryDtos.CancelRequest request) {
        return ApiResponse.success(transfers.cancel(id, request == null ? null : request.reason()), "Transfer cancelled");
    }

    @GetMapping("/low-stock")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<PaginatedResponse<InventoryDtos.StockResponse>> lowStock(
            @RequestParam(required = false) UUID shopId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(inventory.lowStock(shopId, page, size));
    }

    @GetMapping("/history")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<PaginatedResponse<InventoryDtos.MovementResponse>> history(
            @RequestParam(required = false) UUID shopId, @RequestParam(required = false) UUID productId,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(inventory.history(shopId, productId, type, fromDate, toDate, page, size));
    }

    @GetMapping("/batches")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<PaginatedResponse<InventoryDtos.BatchResponse>> batches(
            @RequestParam(required = false) UUID shopId, @RequestParam(required = false) UUID productId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(inventory.batches(shopId, productId, null, null, page, size));
    }

    @GetMapping("/expiring-stock")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<PaginatedResponse<InventoryDtos.BatchResponse>> expiring(
            @RequestParam(required = false) UUID shopId, @RequestParam(defaultValue = "30") int days,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(inventory.expiring(shopId, days, page, size));
    }

    @GetMapping("/expired-stock")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<PaginatedResponse<InventoryDtos.BatchResponse>> expired(
            @RequestParam(required = false) UUID shopId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(inventory.expired(shopId, page, size));
    }

    @GetMapping("/damaged-stock")
    @PreAuthorize("hasAuthority('inventory:read')")
    public ApiResponse<PaginatedResponse<InventoryDtos.MovementResponse>> damaged(
            @RequestParam(required = false) UUID shopId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(inventory.damaged(shopId, fromDate, toDate, page, size));
    }

    @PostMapping("/damaged-stock")
    @PreAuthorize("hasAuthority('inventory:write')")
    public ResponseEntity<ApiResponse<InventoryDtos.OperationResponse>> recordDamage(
            @RequestHeader(value = IdempotencyService.HEADER, required = false) String key,
            @Valid @RequestBody InventoryDtos.DamageRequest request) {
        return idempotent(key, "inventory.damaged-stock", request, HttpStatus.CREATED, "Damaged stock recorded",
                () -> inventory.recordDamage(request));
    }

    private <T> ResponseEntity<ApiResponse<T>> idempotent(String key, String scope, Object request, HttpStatus status,
                                                          String message, Supplier<T> action) {
        @SuppressWarnings("unchecked")
        IdempotencyService.Result<T> result = idempotency.execute(key, scope, request,
                (Class<T>) resultType(scope), action);
        return ResponseEntity.status(status)
                .header("Idempotent-Replayed", Boolean.toString(result.replayed()))
                .body(ApiResponse.success(result.value(), message));
    }

    private static Class<?> resultType(String scope) {
        return scope.equals("inventory.transfers") ? InventoryDtos.TransferResponse.class
                : InventoryDtos.OperationResponse.class;
    }
}
