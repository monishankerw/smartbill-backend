package com.smartbill.inventory.service;

import com.smartbill.common.idempotency.IdempotencyService;
import com.smartbill.common.security.SmartBillRole;
import com.smartbill.common.tenant.TenantContext;
import com.smartbill.common.tenant.TenantPrincipal;
import com.smartbill.common.util.DateTimeUtils;
import com.smartbill.inventory.domain.ReservationStatus;
import com.smartbill.inventory.repository.ReservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Releases reservations that were neither committed nor released in time (the saga's safety net),
 * and purges expired Idempotency-Key records. Safe on several instances: each reservation is
 * locked and re-checked before it is expired.
 */
@Component
public class InventoryMaintenanceJob {

    private static final Logger log = LoggerFactory.getLogger(InventoryMaintenanceJob.class);
    /** Platform-wide principal used only to find work across tenants. */
    private static final TenantPrincipal ROOT = new TenantPrincipal(TenantPrincipal.SYSTEM_USER, null,
            Set.of(SmartBillRole.SUPER_ADMIN), Set.of(), Set.of(), null);

    private final ReservationRepository reservations;
    private final ReservationService reservationService;
    private final IdempotencyService idempotency;
    private final TransactionTemplate tx;
    private volatile Instant lastPurge = Instant.EPOCH;

    public InventoryMaintenanceJob(ReservationRepository reservations, ReservationService reservationService,
                                   IdempotencyService idempotency, TransactionTemplate tx) {
        this.reservations = reservations;
        this.reservationService = reservationService;
        this.idempotency = idempotency;
        this.tx = tx;
    }

    @Scheduled(initialDelayString = "PT30S", fixedDelayString = "${smartbill.inventory.reservation-expiry-interval:PT30S}")
    public void run() {
        int expired = expireReservations();
        if (expired > 0) {
            log.info("Expired {} stock reservation(s)", expired);
        }
        Instant now = DateTimeUtils.nowUtc();
        if (now.isAfter(lastPurge.plus(Duration.ofHours(1)))) {
            lastPurge = now;
            TenantContext.callAs(ROOT, idempotency::purgeExpired);
        }
    }

    public int expireReservations() {
        List<Object[]> due = TenantContext.callAs(ROOT, () -> tx.execute(status ->
                reservations.findExpired(ReservationStatus.RESERVED, DateTimeUtils.nowUtc())));
        int count = 0;
        for (Object[] row : due == null ? List.<Object[]>of() : due) {
            UUID id = (UUID) row[0];
            String tenantId = (String) row[1];
            try {
                if (TenantContext.callAs(TenantPrincipal.system(tenantId), () -> reservationService.expire(id))) {
                    count++;
                }
            } catch (RuntimeException e) {
                log.warn("Could not expire reservation {} of tenant {}: {}", id, tenantId, e.toString());
            }
        }
        return count;
    }
}
