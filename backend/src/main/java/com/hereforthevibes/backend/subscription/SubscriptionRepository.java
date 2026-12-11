package com.hereforthevibes.backend.subscription;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

// Derived queries and bound JPQL parameters only: request data never becomes query text.
public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    List<Subscription> findByUser_IdOrderByNextRenewalDateAsc(Long userId);

    /** Only finds the subscription when it belongs to this user. */
    Optional<Subscription> findByIdAndUser_Id(Long id, Long userId);

    /** Deletes only this user's subscriptions (bound parameter, filtered by owner). For account deletion. */
    long deleteByUser_Id(Long userId);

    boolean existsByUser_IdAndPlaidStreamId(Long userId, String plaidStreamId);

    /** One user's subscriptions with this status renewing from `from` to `to`, both included. */
    List<Subscription> findByUser_IdAndStatusAndNextRenewalDateBetweenOrderByNextRenewalDateAsc(
            Long userId, Subscription.Status status, LocalDate from, LocalDate to);

    /** Every user's subscriptions with this status renewing from `from` to `to`, with the owner loaded. */
    @Query("""
            select s from Subscription s join fetch s.user
            where s.status = :status and s.nextRenewalDate between :from and :to
            order by s.nextRenewalDate""")
    List<Subscription> findRenewingBetween(@Param("status") Subscription.Status status,
                                           @Param("from") LocalDate from, @Param("to") LocalDate to);
}
