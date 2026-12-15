package com.velora.backend.repository.auth;

import com.velora.backend.entity.auth.Otp;
import com.velora.backend.entity.auth.OtpPurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface OtpRepository extends JpaRepository<Otp, Long> {

    Optional<Otp> findTopByEmailAndPurposeOrderByCreatedAtDesc(String email, OtpPurpose purpose);

    long deleteByEmail(String email);

    /**
     * Spends one guess on this OTP, but only if any are left - one atomic statement, so concurrent wrong
     * guesses cannot take more than {@code maxAttempts} between them. 1 = the guess may proceed; 0 = exhausted.
     */
    @Modifying
    @Query("update Otp o set o.attemptCount = o.attemptCount + 1 where o.id = :id and o.attemptCount < :maxAttempts")
    int tryConsumeAttempt(@Param("id") Long id, @Param("maxAttempts") int maxAttempts);

    /** Atomic single-use consume: of two concurrent correct submissions only one sees 1. */
    @Modifying
    @Query("delete from Otp o where o.id = :id")
    int deleteOtpById(@Param("id") Long id);

    @Modifying
    @Query("delete from Otp o where o.email = :email and o.purpose = :purpose")

    int deleteByEmailAndPurpose(@Param("email") String email, @Param("purpose") OtpPurpose purpose);

    @Modifying
    @Query("delete from Otp o where o.expiresAt < :cutoff")
    int deleteByExpiresAtBefore(@Param("cutoff") Instant cutoff);
}
