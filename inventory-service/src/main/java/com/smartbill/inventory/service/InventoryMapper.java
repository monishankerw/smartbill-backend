package com.smartbill.inventory.service;

import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.inventory.domain.ProductInfo;
import com.smartbill.inventory.domain.QuantityLine;
import com.smartbill.inventory.domain.Reservation;
import com.smartbill.inventory.domain.StockBatch;
import com.smartbill.inventory.domain.StockLevel;
import com.smartbill.inventory.domain.StockMovement;
import com.smartbill.inventory.domain.StockTransfer;
import com.smartbill.inventory.web.dto.InventoryDtos;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
public class InventoryMapper {

    public InventoryDtos.StockResponse stock(StockLevel s, ProductInfo p) {
        BigDecimal reorder = p == null ? null : p.getReorderLevel();
        BigDecimal value = s.getAvgCost() == null ? null : s.getAvgCost().multiply(s.getOnHand()).setScale(2, RoundingMode.HALF_UP);
        return new InventoryDtos.StockResponse(s.getShopId().toString(), s.getProductId().toString(),
                p == null ? null : p.getSku(), p == null ? null : p.getName(), p == null ? null : p.getUnitCode(),
                s.getOnHand(), s.getReserved(), s.available(), reorder,
                reorder != null && s.available().compareTo(reorder) <= 0, s.getAvgCost(), value, s.getLastMovementAt());
    }

    public InventoryDtos.MovementResponse movement(StockMovement m) {
        return new InventoryDtos.MovementResponse(m.getId().toString(), m.getShopId().toString(), m.getProductId().toString(),
                m.getType().name(), m.getQuantityChange(), m.getBalanceAfter(), m.getBatchNo(), m.getExpiryDate(),
                m.getUnitCost(), m.getReferenceType(), m.getReferenceId(), m.getReason(), m.getNote(), m.getCreatedBy(),
                m.getCreatedAt());
    }

    public InventoryDtos.BatchResponse batch(StockBatch b, ProductInfo p) {
        LocalDate today = DateTimeUtils.toIst(DateTimeUtils.nowUtc()).toLocalDate();
        return new InventoryDtos.BatchResponse(b.getShopId().toString(), b.getProductId().toString(),
                p == null ? null : p.getSku(), p == null ? null : p.getName(), b.getBatchNo(), b.getExpiryDate(),
                b.getExpiryDate() == null ? null : ChronoUnit.DAYS.between(today, b.getExpiryDate()), b.getQuantity());
    }

    public InventoryDtos.TransferResponse transfer(StockTransfer t) {
        return new InventoryDtos.TransferResponse(t.getId().toString(), t.getFromShopId().toString(),
                t.getToShopId().toString(), t.getStatus().name(), t.getNote(), lines(t.getItems()), t.getDispatchedAt(),
                t.getReceivedAt(), t.getCancelledAt(), t.getCancelReason(), t.getCreatedAt());
    }

    public InventoryDtos.ReservationResponse reservation(Reservation r) {
        return new InventoryDtos.ReservationResponse(r.getId().toString(), r.getReservationKey(), r.getShopId().toString(),
                r.getStatus().name(), lines(r.getItems()), r.getExpiresAt(), r.getClosedAt(), r.getCloseReason());
    }

    private static List<InventoryDtos.LineResponse> lines(List<QuantityLine> items) {
        return items.stream().map(l -> new InventoryDtos.LineResponse(l.getProductId().toString(), l.getQuantity(),
                l.getReceivedQuantity())).toList();
    }
}
