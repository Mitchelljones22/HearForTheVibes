package com.hereforthevibes.backend.notification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

// Derived queries and fixed JPQL only: no query text is built from request data.
public interface NotificationPreferencesRepository extends JpaRepository<NotificationPreferences, Long> {

    /** Users who asked for the weekly summary, with their accounts loaded for the email. */
    @Query("select p from NotificationPreferences p join fetch p.user where p.weeklySummary = true")
    List<NotificationPreferences> findWeeklySummaryRecipients();
}
