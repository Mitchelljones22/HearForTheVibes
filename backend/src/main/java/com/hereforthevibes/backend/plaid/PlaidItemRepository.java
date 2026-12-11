package com.hereforthevibes.backend.plaid;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PlaidItemRepository extends JpaRepository<PlaidItem, Long> {

    List<PlaidItem> findByUser_IdOrderByLinkedAtAsc(Long userId);

    /** Only finds the bank when it belongs to this user. */
    Optional<PlaidItem> findByIdAndUser_Id(Long id, Long userId);

    /** Deletes only this user's banks (bound parameter, filtered by owner). For account deletion. */
    long deleteByUser_Id(Long userId);
}
