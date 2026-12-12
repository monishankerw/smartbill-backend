package com.smartbill.inventory.service;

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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The only code that changes stock. Every change:
 * <ol>
 *   <li>locks the shop/product stock row ({@code SELECT … FOR UPDATE}), creating it first if needed;</li>
 *   <li>checks the product (tracked, decimal quantities only for decimal units) and the quantity;</li>
 *   <li>updates on-hand, reserved and batches (removals first-expiry-first-out);</li>
 *   <li>appends movements (one per batch slice) and publishes stock-changed / low-stock events.</li>
 * </ol>
 * Callers lock several products in ascending product-ID order to avoid deadlocks.
 */
@Component
public class StockLedger {

    /** Where a movement came from. */
    public record Reference(String type, String id, String reason, String note) {
    }

    private final StockLevelRepository levels;
    private final StockBatchRepository batches;
    private final StockMovementRepository movements;
    private final ProductInfoRepository products;
    private final InventoryEventPublisher events;
    private final TransactionTemplate newTransaction;

    public StockLedger(StockLevelRepository levels, StockBatchRepository batches, StockMovementRepository movements,
                       ProductInfoRepository products, InventoryEventPublisher events,
                       PlatformTransactionManager transactionManager) {
        this.levels = levels;
        this.batches = batches;
        this.movements = movements;
        this.products = products;
        this.events = events;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** The product as inventory knows it; 422 if unknown, not tracked, or (for receipts) archived. */
    public ProductInfo trackedProduct(UUID productId, boolean forIncrease) {
        ProductInfo product = products.findById(productId).orElseThrow(() -> new BusinessException(
                ErrorCode.BUSINESS_RULE_VIOLATION, "Product " + productId + " is unknown to inventory (not synchronised yet?)"));
        if (!product.isTrackInventory()) {
            throw new BusinessException("Stock is not tracked for " + product.getSku());
        }
        if (forIncrease && product.isArchived()) {
            throw new BusinessException("Product " + product.getSku() + " is archived");
        }
        return product;
    }

    public void checkQuantity(ProductInfo product, BigDecimal quantity, String field) {
        if (quantity == null || quantity.signum() <= 0) {
            throw new ValidationException(field, "Quantity must be greater than zero");
        }
        if (!product.isAllowDecimal() && quantity.stripTrailingZeros().scale() > 0) {
            throw new ValidationException(field, product.getUnitCode() + " quantities must be whole numbers ("
                    + product.getSku() + ")");
        }
    }

    /** Locks (and if necessary creates) the stock row. */
    @Transactional(propagation = Propagation.MANDATORY)
    public StockLevel lock(UUID shopId, UUID productId) {
        return levels.findForUpdate(shopId, productId).orElseGet(() -> {
            try {
                newTransaction.executeWithoutResult(status -> levels.saveAndFlush(new StockLevel(shopId, productId)));
            } catch (DataIntegrityViolationException e) {
                // Created concurrently by another request: fine, lock it below.
            }
            return levels.findForUpdate(shopId, productId).orElseThrow();
        });
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public List<StockMovement> increase(UUID shopId, ProductInfo product, BigDecimal quantity, MovementType type,
                                        BigDecimal unitCost, String batchNo, LocalDate expiryDate, Reference ref) {
        StockLevel level = lock(shopId, product.getId());
        BigDecimal before = level.available();
        Instant now = DateTimeUtils.nowUtc();
        level.increase(quantity, unitCost, now);
        if (batchNo != null) {
            StockBatch batch = batches.findByShopIdAndProductIdAndBatchNo(shopId, product.getId(), batchNo)
                    .orElseGet(() -> new StockBatch(shopId, product.getId(), batchNo, expiryDate));
            if (batch.getId() != null && expiryDate != null && batch.getExpiryDate() != null
                    && !expiryDate.equals(batch.getExpiryDate())) {
                throw new ValidationException("expiryDate", "Batch " + batchNo + " already has expiry " + batch.getExpiryDate());
            }
            batch.add(quantity);
            batches.save(batch);
        }
        StockMovement movement = movements.save(new StockMovement(shopId, product.getId(), type, scaled(quantity),
                level.getOnHand(), batchNo, expiryDate, unitCost, ref.type(), ref.id(), ref.reason(), ref.note()));
        afterChange(level, product, before, type, quantity, ref);
        return List.of(movement);
    }

    /**
     * Removes stock: from available stock, or (for {@code fromReserved}) from a reservation being
     * committed. A given {@code batchNo} is taken from that batch; otherwise batches are consumed
     * first-expiry-first-out and any remainder from unbatched stock.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<StockMovement> decrease(UUID shopId, ProductInfo product, BigDecimal quantity, MovementType type,
                                        String batchNo, boolean fromReserved, Reference ref) {
        StockLevel level = lock(shopId, product.getId());
        BigDecimal before = level.available();
        BigDecimal startOnHand = level.getOnHand();
        Instant now = DateTimeUtils.nowUtc();
        if (fromReserved) {
            level.commitReservation(quantity, now);
        } else {
            level.decreaseAvailable(quantity, now);
        }
        List<StockMovement> created = new ArrayList<>();
        BigDecimal running = startOnHand;
        BigDecimal remaining = quantity;
        if (batchNo != null) {
            StockBatch batch = batches.findByShopIdAndProductIdAndBatchNo(shopId, product.getId(), batchNo)
                    .orElseThrow(() -> new ValidationException("batchNo", "Unknown batch " + batchNo));
            if (batch.getQuantity().compareTo(quantity) < 0) {
                throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK, "Batch " + batchNo + " has only "
                        + batch.getQuantity().stripTrailingZeros().toPlainString());
            }
            batch.take(quantity);
            running = running.subtract(quantity);
            created.add(movement(shopId, product, type, quantity, running, batch, ref));
            remaining = BigDecimal.ZERO;
        } else {
            for (StockBatch batch : batches.findForUpdate(shopId, product.getId())) {
                if (remaining.signum() == 0) {
                    break;
                }
                BigDecimal taken = batch.take(remaining);
                remaining = remaining.subtract(taken);
                running = running.subtract(taken);
                created.add(movement(shopId, product, type, taken, running, batch, ref));
            }
        }
        if (remaining.signum() > 0) {
            running = running.subtract(remaining);
            created.add(movements.save(new StockMovement(shopId, product.getId(), type, scaled(remaining.negate()),
                    scaled(running), null, null, null, ref.type(), ref.id(), ref.reason(), ref.note())));
        }
        afterChange(level, product, before, type, quantity.negate(), ref);
        return created;
    }

    /** Reserve or release without moving stock (publishes stock-changed for available-stock consumers). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reserve(UUID shopId, ProductInfo product, BigDecimal quantity, Reference ref) {
        StockLevel level = lock(shopId, product.getId());
        BigDecimal before = level.available();
        level.reserve(quantity);
        afterChange(level, product, before, "RESERVE", BigDecimal.ZERO, ref);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void release(UUID shopId, ProductInfo product, BigDecimal quantity, Reference ref) {
        StockLevel level = lock(shopId, product.getId());
        BigDecimal before = level.available();
        level.releaseReservation(quantity);
        afterChange(level, product, before, "RELEASE", BigDecimal.ZERO, ref);
    }

    private StockMovement movement(UUID shopId, ProductInfo product, MovementType type, BigDecimal quantity,
                                   BigDecimal balanceAfter, StockBatch batch, Reference ref) {
        return movements.save(new StockMovement(shopId, product.getId(), type, scaled(quantity.negate()),
                scaled(balanceAfter), batch.getBatchNo(), batch.getExpiryDate(), null, ref.type(), ref.id(),
                ref.reason(), ref.note()));
    }

    private void afterChange(StockLevel level, ProductInfo product, BigDecimal availableBefore, Object type,
                             BigDecimal change, Reference ref) {
        events.stockChanged(level, type.toString(), scaled(change), ref.type(), ref.id());
        BigDecimal reorder = product.getReorderLevel();
        if (reorder != null && availableBefore.compareTo(reorder) > 0 && level.available().compareTo(reorder) <= 0) {
            events.lowStock(level, product);
        }
    }

    private static BigDecimal scaled(BigDecimal value) {
        return value.setScale(StockLevel.QTY_SCALE, java.math.RoundingMode.HALF_UP);
    }
}
