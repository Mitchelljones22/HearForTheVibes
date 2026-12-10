package com.hereforthevibes.backend.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface SentNotificationRepository extends JpaRepository<SentNotification, Long> {

    boolean existsByUser_IdAndTypeAndReferenceKey(Long userId, SentNotification.Type type, String referenceKey);

    @Modifying
    @Query("delete from SentNotification n where n.sentAt < :cutoff")
    int deleteSentBefore(@Param("cutoff") Instant cutoff);
}
