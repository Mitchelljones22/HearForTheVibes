package com.hereforthevibes.backend.password;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

// Every query passes values as bound parameters (:name), never by building query strings,
// so request data can't change the SQL that runs.
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    /**
     * Uses the token in a single statement: returns 1 only for the one request that marks
     * an unused, unexpired token as used. A second request racing with the same link waits
     * for the first to commit, then matches no row.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            update PasswordResetToken t set t.usedAt = :now
            where t.tokenHash = :tokenHash and t.usedAt is null and t.expiresAt > :now""")
    int markUsed(@Param("tokenHash") String tokenHash, @Param("now") Instant now);

    /** Cancels every open link for the user, after a new request or a password change. */
    @Modifying(flushAutomatically = true)
    @Query("update PasswordResetToken t set t.usedAt = :now where t.user.id = :userId and t.usedAt is null")
    int cancelOpenTokens(@Param("userId") Long userId, @Param("now") Instant now);

    @Modifying
    @Query("delete from PasswordResetToken t where t.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
