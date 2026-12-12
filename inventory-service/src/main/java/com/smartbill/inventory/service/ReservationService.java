package com.smartbill.inventory.service;

import com.smartbill.common.exception.BusinessException;
import com.smartbill.common.exception.ErrorCode;
import com.smartbill.common.exception.ResourceNotFoundException;
import com.smartbill.common.exception.ValidationException;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.inventory.config.InventoryProperties;
import com.smartbill.inventory.domain.MovementType;
import com.smartbill.inventory.domain.ProductInfo;
import com.smartbill.inventory.domain.QuantityLine;
import com.smartbill.inventory.domain.Reservation;
import com.smartbill.inventory.domain.ReservationStatus;
import com.smartbill.inventory.events.InventoryEvents;
import com.smartbill.inventory.repository.ReservationRepository;
import com.smartbill.inventory.web.dto.InventoryDtos;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Stock reservations for the billing saga (internal API). Reserve is all-or-nothing and
 * idempotent per {@code reservationKey}; commit and release are idempotent per reservation.
 * A reservation past its expiry can no longer be committed and is released by the expiry job.
 */
@Service
public class ReservationService {

    static final String REF_RESERVATION = "RESERVATION";

    private final ReservationRepository reservations;
    private final StockLedger ledger;
    private final ShopGuard shops;
    private final InventoryMapper mapper;
    private final InventoryEventPublisher events;
    private final InventoryProperties properties;

    public ReservationService(ReservationRepository reservations, StockLedger ledger, ShopGuard shops,
                              InventoryMapper mapper, InventoryEventPublisher events, InventoryProperties properties) {
        this.reservations = reservations;
        this.ledger = ledger;
        this.shops = shops;
        this.mapper = mapper;
        this.events = events;
        this.properties = properties;
    }

    @Transactional
    public InventoryDtos.ReservationResponse reserve(InventoryDtos.ReserveRequest request) {
        UUID shopId = InventoryServiceImpl.uuid(request.shopId());
        Map<UUID, BigDecimal> wanted = new TreeMap<>(Comparator.comparing(UUID::toString));
        for (InventoryDtos.TransferLine line : request.items()) {
            wanted.merge(InventoryServiceImpl.uuid(line.productId()), line.quantity(), BigDecimal::add);
        }
        Reservation existing = reservations.findByReservationKey(request.reservationKey()).orElse(null);
        if (existing != null) {
            if (!existing.getShopId().equals(shopId) || !sameLines(existing, wanted)) {
                throw new BusinessException(ErrorCode.IDEMPOTENCY_KEY_REUSED,
                        "reservationKey " + request.reservationKey() + " was already used for different items");
            }
            return mapper.reservation(existing);
        }
        shops.requireActive(shopId);
        List<QuantityLine> lines = new ArrayList<>();
        List<ProductInfo> products = new ArrayList<>();
        for (Map.Entry<UUID, BigDecimal> entry : wanted.entrySet()) {
            ProductInfo product = ledger.trackedProduct(entry.getKey(), true);
            ledger.checkQuantity(product, entry.getValue(), "quantity");
            products.add(product);
            lines.add(new QuantityLine(entry.getKey(), entry.getValue()));
        }
        Duration ttl = request.ttlSeconds() == null ? properties.getReservationTtl() : Duration.ofSeconds(request.ttlSeconds());
        Reservation reservation = new Reservation(request.reservationKey(), shopId, lines, DateTimeUtils.nowUtc().plus(ttl));
        try {
            reservations.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.IDEMPOTENCY_IN_PROGRESS, "This reservationKey is being processed");
        }
        StockLedger.Reference ref = new StockLedger.Reference(REF_RESERVATION, request.reservationKey(), "RESERVE", null);
        for (int i = 0; i < lines.size(); i++) {
            ledger.reserve(shopId, products.get(i), lines.get(i).getQuantity(), ref);
        }
        events.reservation(reservation, InventoryEvents.RESERVED);
        return mapper.reservation(reservation);
    }

    @Transactional
    public InventoryDtos.ReservationResponse commit(UUID id) {
        Reservation reservation = locked(id);
        Instant now = DateTimeUtils.nowUtc();
        switch (reservation.getStatus()) {
            case COMMITTED -> {
                return mapper.reservation(reservation);
            }
            case RELEASED, EXPIRED -> throw new BusinessException(ErrorCode.CONFLICT,
                    "Reservation is " + reservation.getStatus() + " and can no longer be committed");
            default -> {
            }
        }
        if (!reservation.getExpiresAt().isAfter(now)) {
            close(reservation, ReservationStatus.EXPIRED, "Expired before commit", InventoryEvents.EXPIRED);
            throw new BusinessException(ErrorCode.CONFLICT, "Reservation expired; reserve again");
        }
        StockLedger.Reference ref = new StockLedger.Reference(REF_RESERVATION, reservation.getReservationKey(), "SALE", null);
        for (QuantityLine line : reservation.getItems()) {
            ProductInfo product = ledger.trackedProduct(line.getProductId(), false);
            ledger.decrease(reservation.getShopId(), product, line.getQuantity(), MovementType.SALE, null, true, ref);
        }
        reservation.close(ReservationStatus.COMMITTED, null, now);
        events.reservation(reservation, InventoryEvents.COMMITTED);
        return mapper.reservation(reservation);
    }

    @Transactional
    public InventoryDtos.ReservationResponse release(UUID id, String reason) {
        Reservation reservation = locked(id);
        if (reservation.getStatus() == ReservationStatus.COMMITTED) {
            throw new BusinessException(ErrorCode.CONFLICT, "A committed reservation cannot be released; return the goods instead");
        }
        if (reservation.getStatus() == ReservationStatus.RESERVED) {
            close(reservation, ReservationStatus.RELEASED, reason == null || reason.isBlank() ? "Released" : reason.trim(),
                    InventoryEvents.RELEASED);
        }
        return mapper.reservation(reservation);
    }

    /** Called by the expiry job (running as the reservation's tenant). */
    @Transactional
    public boolean expire(UUID id) {
        Reservation reservation = reservations.findForUpdate(id).orElse(null);
        if (reservation == null || reservation.getStatus() != ReservationStatus.RESERVED
                || reservation.getExpiresAt().isAfter(DateTimeUtils.nowUtc())) {
            return false;
        }
        close(reservation, ReservationStatus.EXPIRED, "Not committed in time", InventoryEvents.EXPIRED);
        return true;
    }

    @Transactional(readOnly = true)
    public InventoryDtos.ReservationResponse get(UUID id) {
        return mapper.reservation(reservations.findById(id).orElseThrow(() -> new ResourceNotFoundException("Reservation", id)));
    }

    private void close(Reservation reservation, ReservationStatus status, String reason, String eventType) {
        StockLedger.Reference ref = new StockLedger.Reference(REF_RESERVATION, reservation.getReservationKey(), status.name(), reason);
        for (QuantityLine line : reservation.getItems()) {
            ProductInfo product = ledger.trackedProduct(line.getProductId(), false);
            ledger.release(reservation.getShopId(), product, line.getQuantity(), ref);
        }
        reservation.close(status, reason, DateTimeUtils.nowUtc());
        events.reservation(reservation, eventType);
    }

    private Reservation locked(UUID id) {
        return reservations.findForUpdate(id).orElseThrow(() -> new ResourceNotFoundException("Reservation", id));
    }

    private static boolean sameLines(Reservation existing, Map<UUID, BigDecimal> wanted) {
        if (existing.getItems().size() != wanted.size()) {
            return false;
        }
        for (QuantityLine line : existing.getItems()) {
            BigDecimal quantity = wanted.get(line.getProductId());
            if (quantity == null || quantity.compareTo(line.getQuantity()) != 0) {
                return false;
            }
        }
        return true;
    }

}
