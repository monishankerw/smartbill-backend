package com.smartbill.inventory.service;

import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.inventory.web.dto.InventoryDtos;

import java.time.LocalDate;
import java.util.UUID;

/** Stock queries and stock-changing operations behind {@code /api/v1/inventory}. */
public interface InventoryService {

    PaginatedResponse<InventoryDtos.StockResponse> stock(UUID shopId, String q, int page, int size);

    InventoryDtos.ProductStockResponse productStock(UUID productId, UUID shopId);

    InventoryDtos.OperationResponse openingStock(InventoryDtos.OpeningStockRequest request);

    InventoryDtos.OperationResponse stockIn(InventoryDtos.StockInRequest request);

    InventoryDtos.OperationResponse stockOut(InventoryDtos.StockOutRequest request);

    InventoryDtos.OperationResponse adjust(InventoryDtos.AdjustmentRequest request);

    InventoryDtos.OperationResponse recordDamage(InventoryDtos.DamageRequest request);

    PaginatedResponse<InventoryDtos.StockResponse> lowStock(UUID shopId, int page, int size);

    PaginatedResponse<InventoryDtos.MovementResponse> history(UUID shopId, UUID productId, String type, LocalDate from,
                                                             LocalDate to, int page, int size);

    PaginatedResponse<InventoryDtos.BatchResponse> batches(UUID shopId, UUID productId, LocalDate expiresFrom,
                                                          LocalDate expiresTo, int page, int size);

    PaginatedResponse<InventoryDtos.BatchResponse> expiring(UUID shopId, int days, int page, int size);

    PaginatedResponse<InventoryDtos.BatchResponse> expired(UUID shopId, int page, int size);

    PaginatedResponse<InventoryDtos.MovementResponse> damaged(UUID shopId, LocalDate from, LocalDate to, int page, int size);

    /** Internal: goods received against a purchase; idempotent per purchase ID. */
    InventoryDtos.OperationResponse purchaseStockIn(InventoryDtos.PurchaseStockInRequest request);
}
