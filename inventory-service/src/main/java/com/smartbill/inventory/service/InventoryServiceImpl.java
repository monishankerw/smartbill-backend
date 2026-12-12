package com.smartbill.inventory.service;

import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.inventory.domain.MovementType;
import com.smartbill.inventory.domain.ProductInfo;
import com.smartbill.inventory.domain.StockBatch;
import com.smartbill.inventory.domain.StockLevel;
import com.smartbill.inventory.domain.StockMovement;
import com.smartbill.inventory.repository.ProductInfoRepository;
import com.smartbill.inventory.repository.StockBatchRepository;
import com.smartbill.inventory.repository.StockLevelRepository;
import com.smartbill.inventory.repository.StockMovementRepository;
import com.smartbill.inventory.web.dto.InventoryDtos;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InventoryServiceImpl implements InventoryService {

    static final int MAX_PAGE_SIZE = 100;
    static final String REF_MANUAL = "MANUAL";
    static final String REF_PURCHASE = "PURCHASE";
    static final String REF_DAMAGE = "DAMAGE";

    private final StockLedger ledger;
    private final ShopGuard shops;
    private final StockLevelRepository levels;
    private final StockBatchRepository batches;
    private final StockMovementRepository movements;
    private final ProductInfoRepository products;
    private final InventoryMapper mapper;

    public InventoryServiceImpl(StockLedger ledger, ShopGuard shops, StockLevelRepository levels,
                                StockBatchRepository batches, StockMovementRepository movements,
                                ProductInfoRepository products, InventoryMapper mapper) {
        this.ledger = ledger;
        this.shops = shops;
        this.levels = levels;
        this.batches = batches;
        this.movements = movements;
        this.products = products;
        this.mapper = mapper;
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<InventoryDtos.StockResponse> stock(UUID shopId, String q, int page, int size) {
        if (shopId != null) {
            shops.requireAccess(shopId);
        }
        List<UUID> visible = shops.visibleShops();
        String pattern = q == null || q.isBlank() ? null : "%" + q.trim().toLowerCase(java.util.Locale.ROOT) + "%";
        Page<StockLevel> result = levels.search(visible == null, visible == null ? List.of() : visible, shopId, pattern,
                pageable(page, size, Sort.by("lastMovementAt").descending()));
        return stockPage(result);
    }

    @Override
    @Transactional(readOnly = true)
    public InventoryDtos.ProductStockResponse productStock(UUID productId, UUID shopId) {
        ProductInfo product = products.findById(productId)
                .orElseThrow(() -> new com.smartbill.common.exception.ResourceNotFoundException("Product", productId));
        List<UUID> visible = shops.visibleShops();
        List<InventoryDtos.StockResponse> rows = levels.findByProductId(productId).stream()
                .filter(s -> shopId == null || s.getShopId().equals(shopId))
                .filter(s -> visible == null || visible.contains(s.getShopId()))
                .sorted(Comparator.comparing(s -> s.getShopId().toString()))
                .map(s -> mapper.stock(s, product)).toList();
        BigDecimal onHand = rows.stream().map(InventoryDtos.StockResponse::onHand).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal available = rows.stream().map(InventoryDtos.StockResponse::available).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new InventoryDtos.ProductStockResponse(productId.toString(), product.getSku(), product.getName(),
                product.getUnitCode(), onHand, available, rows);
    }

    @Override
    @Transactional
    public InventoryDtos.OperationResponse openingStock(InventoryDtos.OpeningStockRequest request) {
        UUID shopId = shops.requireActive(uuid(request.shopId())).getId();
        List<StockMovement> created = new ArrayList<>();
        for (InventoryDtos.ReceiptLine line : sortedReceipts(request.items())) {
            UUID productId = uuid(line.productId());
            ProductInfo product = ledger.trackedProduct(productId, true);
            ledger.checkQuantity(product, line.quantity(), "quantity");
            if (movements.existsByShopIdAndProductId(shopId, productId)) {
                throw new BusinessException(ErrorCode.CONFLICT, "Opening stock can only be set once; "
                        + product.getSku() + " already has stock history in this shop (use an adjustment)");
            }
            created.addAll(ledger.increase(shopId, product, line.quantity(), MovementType.OPENING, line.unitCost(),
                    line.batchNo(), line.expiryDate(), new StockLedger.Reference(REF_MANUAL, null, "OPENING", null)));
        }
        return result(created);
    }

    @Override
    @Transactional
    public InventoryDtos.OperationResponse stockIn(InventoryDtos.StockInRequest request) {
        UUID shopId = shops.requireActive(uuid(request.shopId())).getId();
        return receive(shopId, request.items(), MovementType.STOCK_IN,
                new StockLedger.Reference(REF_MANUAL, blank(request.reference()), "STOCK_IN", blank(request.note())));
    }

    @Override
    @Transactional
    public InventoryDtos.OperationResponse purchaseStockIn(InventoryDtos.PurchaseStockInRequest request) {
        UUID shopId = shops.requireActive(uuid(request.shopId())).getId();
        if (movements.existsByReferenceTypeAndReferenceId(REF_PURCHASE, request.purchaseId())) {
            List<StockMovement> earlier = movements.findByReferenceTypeAndReferenceIdAndTypeOrderByCreatedAt(
                    REF_PURCHASE, request.purchaseId(), MovementType.PURCHASE);
            return result(earlier);
        }
        return receive(shopId, request.items(), MovementType.PURCHASE,
                new StockLedger.Reference(REF_PURCHASE, request.purchaseId(), "PURCHASE", null));
    }

    private InventoryDtos.OperationResponse receive(UUID shopId, List<InventoryDtos.ReceiptLine> items, MovementType type,
                                                    StockLedger.Reference ref) {
        List<StockMovement> created = new ArrayList<>();
        for (InventoryDtos.ReceiptLine line : sortedReceipts(items)) {
            ProductInfo product = ledger.trackedProduct(uuid(line.productId()), true);
            ledger.checkQuantity(product, line.quantity(), "quantity");
            if (line.expiryDate() != null && line.batchNo() == null) {
                throw new ValidationException("batchNo", "An expiry date needs a batch number");
            }
            created.addAll(ledger.increase(shopId, product, line.quantity(), type, line.unitCost(), line.batchNo(),
                    line.expiryDate(), ref));
        }
        return result(created);
    }

    @Override
    @Transactional
    public InventoryDtos.OperationResponse stockOut(InventoryDtos.StockOutRequest request) {
        UUID shopId = shops.requireActive(uuid(request.shopId())).getId();
        List<StockMovement> created = new ArrayList<>();
        List<InventoryDtos.IssueLine> sorted = new ArrayList<>(request.items());
        sorted.sort(Comparator.comparing(InventoryDtos.IssueLine::productId));
        for (InventoryDtos.IssueLine line : sorted) {
            ProductInfo product = ledger.trackedProduct(uuid(line.productId()), false);
            ledger.checkQuantity(product, line.quantity(), "quantity");
            created.addAll(ledger.decrease(shopId, product, line.quantity(), MovementType.STOCK_OUT, line.batchNo(), false,
                    new StockLedger.Reference(REF_MANUAL, null, request.reason(), blank(request.note()))));
        }
        return result(created);
    }

    @Override
    @Transactional
    public InventoryDtos.OperationResponse adjust(InventoryDtos.AdjustmentRequest request) {
        UUID shopId = shops.requireActive(uuid(request.shopId())).getId();
        List<StockMovement> created = new ArrayList<>();
        List<InventoryDtos.AdjustmentLine> sorted = new ArrayList<>(request.items());
        sorted.sort(Comparator.comparing(InventoryDtos.AdjustmentLine::productId));
        StockLedger.Reference ref = new StockLedger.Reference(REF_MANUAL, null, request.reason(), blank(request.note()));
        for (InventoryDtos.AdjustmentLine line : sorted) {
            if ((line.countedQuantity() == null) == (line.quantityChange() == null)) {
                throw new ValidationException("items", "Give either countedQuantity or quantityChange for each line");
            }
            ProductInfo product = ledger.trackedProduct(uuid(line.productId()), false);
            BigDecimal change = line.quantityChange();
            if (line.countedQuantity() != null) {
                if (line.batchNo() != null) {
                    throw new ValidationException("batchNo", "Counts are per product; adjust batches with quantityChange");
                }
                StockLevel level = ledger.lock(shopId, product.getId());
                change = line.countedQuantity().subtract(level.getOnHand());
                if (line.countedQuantity().signum() > 0) {
                    ledger.checkQuantity(product, line.countedQuantity(), "countedQuantity");
                }
            }
            if (change.signum() == 0) {
                continue;
            }
            ledger.checkQuantity(product, change.abs(), "quantityChange");
            created.addAll(change.signum() > 0
                    ? ledger.increase(shopId, product, change, MovementType.ADJUSTMENT, null, line.batchNo(),
                    line.expiryDate(), ref)
                    : ledger.decrease(shopId, product, change.abs(), MovementType.ADJUSTMENT, line.batchNo(), false, ref));
        }
        return result(created);
    }

    @Override
    @Transactional
    public InventoryDtos.OperationResponse recordDamage(InventoryDtos.DamageRequest request) {
        UUID shopId = shops.requireActive(uuid(request.shopId())).getId();
        ProductInfo product = ledger.trackedProduct(uuid(request.productId()), false);
        ledger.checkQuantity(product, request.quantity(), "quantity");
        return result(ledger.decrease(shopId, product, request.quantity(), MovementType.DAMAGE, request.batchNo(), false,
                new StockLedger.Reference(REF_DAMAGE, null, request.reason(), blank(request.note()))));
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<InventoryDtos.StockResponse> lowStock(UUID shopId, int page, int size) {
        if (shopId != null) {
            shops.requireAccess(shopId);
        }
        List<UUID> visible = shops.visibleShops();
        return stockPage(levels.lowStock(visible == null, visible == null ? List.of() : visible, shopId,
                pageable(page, size, Sort.by("shopId", "productId"))));
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<InventoryDtos.MovementResponse> history(UUID shopId, UUID productId, String type,
                                                                    LocalDate from, LocalDate to, int page, int size) {
        MovementType movementType = null;
        if (type != null && !type.isBlank()) {
            try {
                movementType = MovementType.valueOf(type.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new ValidationException("type", "Unknown movement type " + type);
            }
        }
        return movementPage(shopId, productId, movementType, from, to, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<InventoryDtos.MovementResponse> damaged(UUID shopId, LocalDate from, LocalDate to,
                                                                    int page, int size) {
        return movementPage(shopId, null, MovementType.DAMAGE, from, to, page, size);
    }

    private PaginatedResponse<InventoryDtos.MovementResponse> movementPage(UUID shopId, UUID productId, MovementType type,
                                                                          LocalDate from, LocalDate to, int page, int size) {
        if (shopId != null) {
            shops.requireAccess(shopId);
        }
        if (from != null && to != null && to.isBefore(from)) {
            throw new ValidationException("to", "Must not be before from");
        }
        List<UUID> visible = shops.visibleShops();
        Page<StockMovement> result = movements.search(visible == null, visible == null ? List.of() : visible, shopId,
                productId, type, from == null ? null : DateTimeUtils.startOfDay(from, DateTimeUtils.IST),
                to == null ? null : DateTimeUtils.endOfDayExclusive(to, DateTimeUtils.IST),
                pageable(page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending())));
        return PaginatedResponse.of(result.getContent().stream().map(mapper::movement).toList(), result.getTotalElements(),
                result.getNumber(), result.getSize());
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<InventoryDtos.BatchResponse> batches(UUID shopId, UUID productId, LocalDate expiresFrom,
                                                                 LocalDate expiresTo, int page, int size) {
        return batchPage(shopId, productId, expiresFrom, expiresTo, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<InventoryDtos.BatchResponse> expiring(UUID shopId, int days, int page, int size) {
        if (days < 0 || days > 365) {
            throw new ValidationException("days", "Must be between 0 and 365");
        }
        LocalDate today = today();
        return batchPage(shopId, null, today, today.plusDays(days), page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResponse<InventoryDtos.BatchResponse> expired(UUID shopId, int page, int size) {
        return batchPage(shopId, null, LocalDate.of(1970, 1, 1), today().minusDays(1), page, size);
    }

    private PaginatedResponse<InventoryDtos.BatchResponse> batchPage(UUID shopId, UUID productId, LocalDate from,
                                                                    LocalDate to, int page, int size) {
        if (shopId != null) {
            shops.requireAccess(shopId);
        }
        List<UUID> visible = shops.visibleShops();
        Page<StockBatch> result = batches.search(visible == null, visible == null ? List.of() : visible, shopId, productId,
                from, to, pageable(page, size, Sort.by("expiryDate").and(Sort.by("batchNo"))));
        Map<UUID, ProductInfo> productMap = productsOf(result.getContent().stream().map(StockBatch::getProductId).toList());
        return PaginatedResponse.of(result.getContent().stream()
                        .map(b -> mapper.batch(b, productMap.get(b.getProductId()))).toList(),
                result.getTotalElements(), result.getNumber(), result.getSize());
    }

    private PaginatedResponse<InventoryDtos.StockResponse> stockPage(Page<StockLevel> result) {
        Map<UUID, ProductInfo> productMap = productsOf(result.getContent().stream().map(StockLevel::getProductId).toList());
        return PaginatedResponse.of(result.getContent().stream()
                        .map(s -> mapper.stock(s, productMap.get(s.getProductId()))).toList(),
                result.getTotalElements(), result.getNumber(), result.getSize());
    }

    private InventoryDtos.OperationResponse result(List<StockMovement> created) {
        Map<String, StockLevel> touched = new LinkedHashMap<>();
        for (StockMovement m : created) {
            levels.findByShopIdAndProductId(m.getShopId(), m.getProductId())
                    .ifPresent(level -> touched.put(m.getShopId() + ":" + m.getProductId(), level));
        }
        Map<UUID, ProductInfo> productMap = productsOf(touched.values().stream().map(StockLevel::getProductId).toList());
        return new InventoryDtos.OperationResponse(created.stream().map(mapper::movement).toList(),
                touched.values().stream().map(s -> mapper.stock(s, productMap.get(s.getProductId()))).toList());
    }

    private Map<UUID, ProductInfo> productsOf(List<UUID> ids) {
        Map<UUID, ProductInfo> map = new HashMap<>();
        products.findAllById(ids.stream().distinct().toList()).forEach(p -> map.put(p.getId(), p));
        return map;
    }

    private static List<InventoryDtos.ReceiptLine> sortedReceipts(List<InventoryDtos.ReceiptLine> items) {
        List<InventoryDtos.ReceiptLine> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparing(InventoryDtos.ReceiptLine::productId));
        return sorted;
    }

    static LocalDate today() {
        return DateTimeUtils.toIst(DateTimeUtils.nowUtc()).toLocalDate();
    }

    static UUID uuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ValidationException("id", "Not a valid ID: " + value);
        }
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    static PageRequest pageable(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE), sort);
    }

}
