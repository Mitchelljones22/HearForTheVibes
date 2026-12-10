package com.hereforthevibes.backend.emailchange;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

// Every query passes values as bound parameters (:name), never by building query strings.
public interface EmailChangeTokenRepository extends JpaRepository<EmailChangeToken, Long> {

    Optional<EmailChangeToken> findByTokenHash(String tokenHash);

    /** The user's open request, if any: the email shown as "waiting for confirmation". */
    Optional<EmailChangeToken> findFirstByUser_IdAndUsedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(
            Long userId, Instant now);

    /** Uses the token in one statement, so two requests with the same link can't both succeed. */
    @Modifying(flushAutomatically = true)
    @Query("""
            update EmailChangeToken t set t.usedAt = :now
            where t.tokenHash = :tokenHash and t.usedAt is null and t.expiresAt > :now""")
    int markUsed(@Param("tokenHash") String tokenHash, @Param("now") Instant now);

    /** Retires the user's open requests: only the newest link works. */
    @Modifying(flushAutomatically = true)
    @Query("update EmailChangeToken t set t.usedAt = :now where t.user.id = :userId and t.usedAt is null")
    int cancelOpenTokens(@Param("userId") Long userId, @Param("now") Instant now);

    @Modifying
    @Query("delete from EmailChangeToken t where t.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
