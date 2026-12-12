package com.smartbill.auth.repository;

import com.smartbill.auth.domain.PasswordResetChallenge;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PasswordResetChallengeRepository extends JpaRepository<PasswordResetChallenge, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from PasswordResetChallenge c
            where c.userId = :userId and c.consumedAt is null
            order by c.createdAt desc""")
    List<PasswordResetChallenge> findOpenForUpdate(@Param("userId") UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from PasswordResetChallenge c where c.resetTokenHash = :hash")
    Optional<PasswordResetChallenge> findForUpdateByResetTokenHash(@Param("hash") String hash);

    @Modifying
    @Query("delete from PasswordResetChallenge c where c.createdAt < :cutoff")
    int deleteCreatedBefore(@Param("cutoff") Instant cutoff);
}
