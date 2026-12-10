package com.hereforthevibes.backend.notification;

import com.hereforthevibes.backend.auth.SessionUser;
import com.hereforthevibes.backend.common.ApiErrors;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The logged-in user's notification settings and in-app alerts. The user always comes from
 * the session, never from the request, so nobody can read or change someone else's.
 *
 *   PUT /api/profile/notifications  body NotificationSettings -> saved NotificationSettings
 *                                   400 { errors: { field } }
 *   GET /api/notifications          -> UpcomingRenewal[] for the popups, soonest first
 */
@RestController
public class NotificationController {
    private final NotificationPreferencesService preferences;
    private final NotificationService notifications;

    public NotificationController(NotificationPreferencesService preferences, NotificationService notifications) {
        this.preferences = preferences;
        this.notifications = notifications;
    }

    @PutMapping("/api/profile/notifications")
    public ResponseEntity<?> updateSettings(@Valid @RequestBody UpdateNotificationsRequest request,
                                            BindingResult bindingResult, HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        if (bindingResult.hasErrors()) return ApiErrors.fromValidation(bindingResult);
        return ResponseEntity.ok(preferences.update(userId, request.toSettings()));
    }

    @GetMapping("/api/notifications")
    public ResponseEntity<?> list(HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok(notifications.upcomingRenewals(userId));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<?> handleUnreadableRequest() {
        return ApiErrors.of(HttpStatus.BAD_REQUEST, "form", "Send a valid request.");
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> handleDatabaseFailure() {
        return ApiErrors.of(HttpStatus.SERVICE_UNAVAILABLE, "form",
                "Notifications are temporarily unavailable. Try again.");
    }
}
