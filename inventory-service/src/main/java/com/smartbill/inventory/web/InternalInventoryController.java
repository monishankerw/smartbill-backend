package com.smartbill.inventory.web;

import com.smartbill.common.dto.ApiResponse;
import com.smartbill.inventory.service.InventoryService;
import com.smartbill.inventory.service.ReservationService;
import com.smartbill.inventory.web.dto.InventoryDtos;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Backend-only stock API for the billing saga and purchases (service token; tenant in X-Tenant-Id).
 * Every operation is idempotent: reserve by {@code reservationKey}, commit/release by reservation
 * state, purchase stock-in by {@code purchaseId}.
 */
@RestController
@RequestMapping("/internal/v1/inventory")
public class InternalInventoryController {

    private final ReservationService reservations;
    private final InventoryService inventory;

    public InternalInventoryController(ReservationService reservations, InventoryService inventory) {
        this.reservations = reservations;
        this.inventory = inventory;
    }

    /** All-or-nothing; 409 INSUFFICIENT_STOCK if any line cannot be reserved. */
    @PostMapping("/reserve")
    public ApiResponse<InventoryDtos.ReservationResponse> reserve(@Valid @RequestBody InventoryDtos.ReserveRequest request) {
        return ApiResponse.success(reservations.reserve(request), "Stock reserved");
    }

    @PostMapping("/commit")
    public ApiResponse<InventoryDtos.ReservationResponse> commit(@Valid @RequestBody InventoryDtos.ReservationActionRequest request) {
        return ApiResponse.success(reservations.commit(UUID.fromString(request.reservationId())), "Reservation committed");
    }

    @PostMapping("/release")
    public ApiResponse<InventoryDtos.ReservationResponse> release(@Valid @RequestBody InventoryDtos.ReservationActionRequest request) {
        return ApiResponse.success(reservations.release(UUID.fromString(request.reservationId()), request.reason()),
                "Reservation released");
    }

    @GetMapping("/reservations/{id}")
    public ApiResponse<InventoryDtos.ReservationResponse> reservation(@PathVariable UUID id) {
        return ApiResponse.success(reservations.get(id));
    }

    @PostMapping("/purchase-stock-in")
    public ApiResponse<InventoryDtos.OperationResponse> purchaseStockIn(
            @Valid @RequestBody InventoryDtos.PurchaseStockInRequest request) {
        return ApiResponse.success(inventory.purchaseStockIn(request), "Goods received");
    }
}
