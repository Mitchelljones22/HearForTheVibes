package com.hereforthevibes.backend.subscription;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    List<Subscription> findByUser_IdOrderByNextRenewalDateAsc(Long userId);

    /** Only finds the subscription when it belongs to this user. */
    Optional<Subscription> findByIdAndUser_Id(Long id, Long userId);

    boolean existsByUser_IdAndPlaidStreamId(Long userId, String plaidStreamId);
}
