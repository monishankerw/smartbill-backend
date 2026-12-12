package com.smartbill.inventory.repository;

import com.smartbill.inventory.domain.Reservation;
import com.smartbill.inventory.domain.ReservationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    Optional<Reservation> findByReservationKey(String reservationKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.id = :id")
    Optional<Reservation> findForUpdate(@Param("id") UUID id);

    /** Used by the expiry job running as platform root (all tenants). */
    @Query("select r.id, r.tenantId from Reservation r where r.status = :status and r.expiresAt < :now")
    List<Object[]> findExpired(@Param("status") ReservationStatus status, @Param("now") Instant now);
}
