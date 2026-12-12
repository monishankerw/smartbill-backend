package com.smartbill.inventory.service;

import com.smartbill.common.dto.PaginatedResponse;
import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.inventory.domain.MovementType;
import com.smartbill.inventory.domain.ProductInfo;
import com.smartbill.inventory.domain.QuantityLine;
import com.smartbill.inventory.domain.StockMovement;
import com.smartbill.inventory.domain.StockTransfer;
import com.smartbill.inventory.domain.TransferStatus;
import com.smartbill.inventory.repository.StockMovementRepository;
import com.smartbill.inventory.repository.TransferRepository;
import com.smartbill.inventory.web.dto.InventoryDtos;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Shop-to-shop transfers: create (REQUESTED) → dispatch (stock leaves the source, IN_TRANSIT) →
 * receive (stock arrives with the same batches; a shortfall stays recorded) or cancel (stock
 * returns to the source if it had left).
 */
@Service
public class TransferService {

    static final String REF_TRANSFER = "TRANSFER";

    private final TransferRepository transfers;
    private final StockMovementRepository movements;
    private final StockLedger ledger;
    private final ShopGuard shops;
    private final InventoryMapper mapper;

    public TransferService(TransferRepository transfers, StockMovementRepository movements, StockLedger ledger,
                           ShopGuard shops, InventoryMapper mapper) {
        this.transfers = transfers;
        this.movements = movements;
        this.ledger = ledger;
        this.shops = shops;
        this.mapper = mapper;
    }

    @Transactional
    public InventoryDtos.TransferResponse create(InventoryDtos.TransferRequest request) {
        UUID from = InventoryServiceImpl.uuid(request.fromShopId());
        UUID to = InventoryServiceImpl.uuid(request.toShopId());
        if (from.equals(to)) {
            throw new ValidationException("toShopId", "Choose a different destination shop");
        }
        shops.requireActive(from);
        shops.requireActive(to);
        List<QuantityLine> lines = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (InventoryDtos.TransferLine line : request.items()) {
            UUID productId = InventoryServiceImpl.uuid(line.productId());
            if (!seen.add(productId)) {
                throw new ValidationException("items", "Each product may appear only once");
            }
            ProductInfo product = ledger.trackedProduct(productId, true);
            ledger.checkQuantity(product, line.quantity(), "quantity");
            lines.add(new QuantityLine(productId, line.quantity()));
        }
        StockTransfer transfer = new StockTransfer(from, to, lines, blank(request.note()));
        transfers.save(transfer);
        return mapper.transfer(transfer);
    }

    @Transactional(readOnly = true)
    public PaginatedResponse<InventoryDtos.TransferResponse> list(UUID shopId, String status, int page, int size) {
        if (shopId != null) {
            shops.requireAccess(shopId);
        }
        TransferStatus filter = null;
        if (status != null && !status.isBlank()) {
            try {
                filter = TransferStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new ValidationException("status", "Unknown transfer status " + status);
            }
        }
        List<UUID> visible = shops.visibleShops();
        Page<StockTransfer> result = transfers.search(visible == null, visible == null ? List.of() : visible, shopId,
                filter, InventoryServiceImpl.pageable(page, size, Sort.by("createdAt").descending()));
        return PaginatedResponse.of(result.getContent().stream().map(mapper::transfer).toList(), result.getTotalElements(),
                result.getNumber(), result.getSize());
    }

    @Transactional(readOnly = true)
    public InventoryDtos.TransferResponse get(UUID id) {
        StockTransfer transfer = transfers.findById(id).orElseThrow(() -> new ResourceNotFoundException("Transfer", id));
        requireEitherShop(transfer);
        return mapper.transfer(transfer);
    }

    @Transactional
    public InventoryDtos.TransferResponse dispatch(UUID id) {
        StockTransfer transfer = locked(id);
        shops.requireActive(transfer.getFromShopId());
        if (transfer.getStatus() == TransferStatus.IN_TRANSIT) {
            return mapper.transfer(transfer);
        }
        transfer.markDispatched(DateTimeUtils.nowUtc());
        StockLedger.Reference ref = new StockLedger.Reference(REF_TRANSFER, id.toString(), "TRANSFER", null);
        for (QuantityLine line : sorted(transfer.getItems())) {
            ProductInfo product = ledger.trackedProduct(line.getProductId(), false);
            ledger.decrease(transfer.getFromShopId(), product, line.getQuantity(), MovementType.TRANSFER_OUT, null, false, ref);
        }
        return mapper.transfer(transfer);
    }

    @Transactional
    public InventoryDtos.TransferResponse receive(UUID id, InventoryDtos.ReceiveRequest request) {
        StockTransfer transfer = locked(id);
        shops.requireActive(transfer.getToShopId());
        if (transfer.getStatus() == TransferStatus.RECEIVED) {
            return mapper.transfer(transfer);
        }
        Map<UUID, BigDecimal> received = new HashMap<>();
        if (request != null && request.items() != null) {
            for (InventoryDtos.TransferLine line : request.items()) {
                received.put(InventoryServiceImpl.uuid(line.productId()), line.quantity());
            }
        }
        transfer.markReceived(DateTimeUtils.nowUtc());
        String note = request == null ? null : blank(request.note());
        StockLedger.Reference ref = new StockLedger.Reference(REF_TRANSFER, id.toString(), "TRANSFER", note);
        for (QuantityLine line : sorted(transfer.getItems())) {
            BigDecimal arrived = received.getOrDefault(line.getProductId(), line.getQuantity());
            if (arrived.signum() < 0 || arrived.compareTo(line.getQuantity()) > 0) {
                throw new ValidationException("items", "Received quantity must be between 0 and the dispatched quantity");
            }
            line.setReceivedQuantity(arrived);
            moveSlices(transfer, line.getProductId(), arrived, transfer.getToShopId(), MovementType.TRANSFER_IN, ref);
        }
        return mapper.transfer(transfer);
    }

    @Transactional
    public InventoryDtos.TransferResponse cancel(UUID id, String reason) {
        StockTransfer transfer = locked(id);
        shops.requireAccess(transfer.getFromShopId());
        if (transfer.getStatus() == TransferStatus.CANCELLED) {
            return mapper.transfer(transfer);
        }
        boolean wasInTransit = transfer.getStatus() == TransferStatus.IN_TRANSIT;
        transfer.markCancelled(blank(reason), DateTimeUtils.nowUtc());
        if (wasInTransit) {
            StockLedger.Reference ref = new StockLedger.Reference(REF_TRANSFER, id.toString(), "TRANSFER_CANCELLED", blank(reason));
            for (QuantityLine line : sorted(transfer.getItems())) {
                moveSlices(transfer, line.getProductId(), line.getQuantity(), transfer.getFromShopId(),
                        MovementType.TRANSFER_RETURN, ref);
            }
        }
        return mapper.transfer(transfer);
    }

    /** Re-adds {@code quantity} at {@code shopId} using the batch slices recorded when the transfer was dispatched. */
    private void moveSlices(StockTransfer transfer, UUID productId, BigDecimal quantity, UUID shopId, MovementType type,
                            StockLedger.Reference ref) {
        if (quantity.signum() == 0) {
            return;
        }
        ProductInfo product = ledger.trackedProduct(productId, false);
        BigDecimal remaining = quantity;
        for (StockMovement slice : movements.findByReferenceTypeAndReferenceIdAndTypeOrderByCreatedAt(REF_TRANSFER,
                transfer.getId().toString(), MovementType.TRANSFER_OUT)) {
            if (!slice.getProductId().equals(productId) || remaining.signum() == 0) {
                continue;
            }
            BigDecimal portion = slice.getQuantityChange().abs().min(remaining);
            remaining = remaining.subtract(portion);
            ledger.increase(shopId, product, portion, type, null, slice.getBatchNo(), slice.getExpiryDate(), ref);
        }
        if (remaining.signum() > 0) {
            throw new BusinessException("Transfer " + transfer.getId() + " has no dispatched stock to move for " + productId);
        }
    }

    private void requireEitherShop(StockTransfer transfer) {
        try {
            shops.requireAccess(transfer.getFromShopId());
        } catch (RuntimeException e) {
            shops.requireAccess(transfer.getToShopId());
        }
    }

    private StockTransfer locked(UUID id) {
        StockTransfer transfer = transfers.findForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Transfer", id));
        requireEitherShop(transfer);
        return transfer;
    }

    private static List<QuantityLine> sorted(List<QuantityLine> lines) {
        List<QuantityLine> copy = new ArrayList<>(lines);
        copy.sort(Comparator.comparing(l -> l.getProductId().toString()));
        return copy;
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
