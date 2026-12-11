package com.hereforthevibes.backend.profile;

import com.hereforthevibes.backend.auth.SessionUser;
import com.hereforthevibes.backend.common.ApiErrors;
import com.hereforthevibes.backend.emailchange.TooManyEmailChangesException;
import com.hereforthevibes.backend.password.ChangePasswordRequest;
import com.hereforthevibes.backend.password.IncorrectPasswordException;
import com.hereforthevibes.backend.password.PasswordChangeService;
import com.hereforthevibes.backend.password.SamePasswordException;
import com.hereforthevibes.backend.user.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * The logged-in user's account settings, and deleting the account. The user always comes from the session, never from
 * the URL or body, so nobody can read or change another person's profile.
 *
 *   GET  /api/profile           -> ProfileResponse
 *   PUT  /api/profile           body { firstName, lastName, email, phone, currentPassword? } -> ProfileResponse
 *        Name and phone are saved at once. A new email needs currentPassword and only takes effect
 *        once the link emailed to it is opened; until then it is returned as pendingEmail.
 *        400  { errors: { field } } invalid, or wrong currentPassword
 *        401  not logged in, or signed out after too many wrong current passwords
 *        409  { errors: { email | phone } } used by another account
 *        429  { errors: { form } } too many email change requests
 *
 *   POST /api/profile/password  body { currentPassword, newPassword }
 *        204  changed; this session stays signed in under a new ID, every other one ends
 *        400  { errors: { currentPassword } } wrong, or { errors: { newPassword } } weak or unchanged
 *        401  not logged in, or signed out after too many wrong current passwords
 *
 *   DELETE /api/profile         body { password, confirmPassword, confirmed: true }
 *        204  account and everything it owns deleted; this session ends
 *        400  { errors: { password | confirmPassword | confirmed } } missing, mismatched or wrong
 *        401  not logged in, or signed out after too many wrong passwords
 */
@RestController
public class ProfileController {
    static final int MAX_FAILED_PASSWORD_CHECKS = 5;
    private static final Logger log = LoggerFactory.getLogger(ProfileController.class);

    private final PasswordChangeService passwordChangeService;
    private final ProfileService profileService;
    private final AccountDeletionService accountDeletionService;

    public ProfileController(PasswordChangeService passwordChangeService, ProfileService profileService,
                             AccountDeletionService accountDeletionService) {
        this.passwordChangeService = passwordChangeService;
        this.profileService = profileService;
        this.accountDeletionService = accountDeletionService;
    }

    @GetMapping("/api/profile")
    public ResponseEntity<?> view(HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok(profileService.view(userId));
    }

    @PutMapping("/api/profile")
    public ResponseEntity<?> update(@Valid @RequestBody UpdateProfileRequest request, BindingResult bindingResult,
                                    HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        if (bindingResult.hasErrors()) return ApiErrors.fromValidation(bindingResult);

        try {
            ProfileResponse profile = profileService.update(userId, request);
            SessionUser.clearFailedPasswordChecks(httpRequest);
            return ResponseEntity.ok(profile);
        } catch (IncorrectPasswordException exception) {
            return handleWrongCurrentPassword(httpRequest, userId, exception);
        }
    }

    @PostMapping("/api/profile/password")
    public ResponseEntity<?> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                            BindingResult bindingResult, HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        if (bindingResult.hasErrors()) return ApiErrors.fromValidation(bindingResult);

        try {
            User user = passwordChangeService.changePassword(userId, request.currentPassword(), request.newPassword());
            SessionUser.clearFailedPasswordChecks(httpRequest);
            SessionUser.refreshAfterPasswordChange(httpRequest, user);
            return ResponseEntity.noContent().build();
        } catch (IncorrectPasswordException exception) {
            return handleWrongCurrentPassword(httpRequest, userId, exception);
        }
    }

    /** Deletes the session's own account. The account is never chosen by the request. */
    @DeleteMapping("/api/profile")
    public ResponseEntity<?> deleteAccount(@Valid @RequestBody DeleteAccountRequest request,
                                           BindingResult bindingResult, HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        if (bindingResult.hasErrors()) return ApiErrors.fromValidation(bindingResult);
        if (!request.passwordsMatch()) {
            return ApiErrors.of(HttpStatus.BAD_REQUEST, "confirmPassword", "Passwords do not match.");
        }

        try {
            accountDeletionService.delete(userId, request.password());
        } catch (IncorrectPasswordException exception) {
            return handleWrongPassword(httpRequest, userId, "password", "Password is incorrect.");
        } catch (DataAccessException exception) {
            // The transaction rolled back, so nothing was deleted.
            log.error("Could not delete account {}", userId, exception);
            return ApiErrors.of(HttpStatus.SERVICE_UNAVAILABLE, "form",
                    "Your account could not be deleted right now. Nothing was removed. Try again.");
        }
        SessionUser.end(httpRequest);
        log.info("Deleted account {} at the user's request", userId);
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<?> handleWrongCurrentPassword(HttpServletRequest httpRequest, Long userId,
                                                         IncorrectPasswordException exception) {
        return handleWrongPassword(httpRequest, userId, "currentPassword", exception.getMessage());
    }

    // Wrong passwords on any profile form share one count per session.
    private ResponseEntity<?> handleWrongPassword(HttpServletRequest httpRequest, Long userId,
                                                  String field, String message) {
        if (SessionUser.recordFailedPasswordCheck(httpRequest) < MAX_FAILED_PASSWORD_CHECKS) {
            return ApiErrors.of(HttpStatus.BAD_REQUEST, field, message);
        }
        SessionUser.end(httpRequest);
        log.warn("Signed out user {} after {} wrong current passwords", userId, MAX_FAILED_PASSWORD_CHECKS);
        return ApiErrors.of(HttpStatus.UNAUTHORIZED, "form",
                "Too many incorrect attempts. Sign in again to continue.");
    }

    @ExceptionHandler(CurrentPasswordRequiredException.class)
    public ResponseEntity<?> handleMissingPassword(CurrentPasswordRequiredException exception) {
        return ApiErrors.of(HttpStatus.BAD_REQUEST, "currentPassword", exception.getMessage());
    }

    @ExceptionHandler(ProfileConflictException.class)
    public ResponseEntity<?> handleConflict(ProfileConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("errors", exception.getErrors()));
    }

    // Another account saved the same phone number between the check and the update.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<?> handleConcurrentConflict() {
        return ApiErrors.of(HttpStatus.CONFLICT, "phone", "Phone number already registered.");
    }

    @ExceptionHandler(TooManyEmailChangesException.class)
    public ResponseEntity<?> handleTooManyEmailChanges(TooManyEmailChangesException exception) {
        return ApiErrors.of(HttpStatus.TOO_MANY_REQUESTS, "form", exception.getMessage());
    }

    @ExceptionHandler(AccountNotFoundException.class)
    public ResponseEntity<?> handleMissingAccount(HttpServletRequest httpRequest) {
        SessionUser.end(httpRequest);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }

    @ExceptionHandler(SamePasswordException.class)
    public ResponseEntity<?> handleSamePassword(SamePasswordException exception) {
        return ApiErrors.of(HttpStatus.BAD_REQUEST, "newPassword", exception.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<?> handleUnreadableRequest() {
        // Do not return or log parser exceptions, which may contain submitted passwords.
        return ApiErrors.of(HttpStatus.BAD_REQUEST, "form", "Send a valid request.");
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> handleDatabaseFailure() {
        return ApiErrors.of(HttpStatus.SERVICE_UNAVAILABLE, "form",
                "Your profile could not be saved right now. Try again.");
    }
}
