package com.smartbill.auth.repository;

import com.smartbill.auth.domain.OtpChallenge;
import com.smartbill.auth.domain.OtpPurpose;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OtpChallengeRepository extends JpaRepository<OtpChallenge, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from OtpChallenge c
            where c.userId = :userId and c.purpose = :purpose and c.consumedAt is null
            order by c.createdAt desc""")
    List<OtpChallenge> findOpenForUpdate(@Param("userId") UUID userId, @Param("purpose") OtpPurpose purpose);
}
