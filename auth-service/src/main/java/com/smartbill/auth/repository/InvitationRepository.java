package com.smartbill.auth.repository;

import com.smartbill.auth.domain.Invitation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invitation i where i.tokenHash = :hash")
    Optional<Invitation> findForUpdateByTokenHash(@Param("hash") String hash);

    @Query("select i from Invitation i where i.userId = :userId and i.acceptedAt is null and i.revokedAt is null")
    List<Invitation> findOpenByUserId(@Param("userId") UUID userId);
}
