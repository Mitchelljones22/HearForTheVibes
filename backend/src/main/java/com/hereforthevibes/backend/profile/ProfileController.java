package com.hereforthevibes.backend.profile;

import com.hereforthevibes.backend.auth.SessionUser;
import com.hereforthevibes.backend.common.ApiErrors;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * The logged-in user's account settings.
 *
 *   POST /api/profile/password  body { currentPassword, newPassword }
 *        204  changed; this session stays signed in under a new ID, every other one ends
 *        400  { errors: { currentPassword } } wrong, or { errors: { newPassword } } weak or unchanged
 *        401  not logged in, or signed out after too many wrong current passwords
 */
@RestController
public class ProfileController {
    static final int MAX_FAILED_PASSWORD_CHECKS = 5;
    private static final Logger log = LoggerFactory.getLogger(ProfileController.class);

    private final PasswordChangeService passwordChangeService;

    public ProfileController(PasswordChangeService passwordChangeService) {
        this.passwordChangeService = passwordChangeService;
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

    private ResponseEntity<?> handleWrongCurrentPassword(HttpServletRequest httpRequest, Long userId,
                                                         IncorrectPasswordException exception) {
        if (SessionUser.recordFailedPasswordCheck(httpRequest) < MAX_FAILED_PASSWORD_CHECKS) {
            return ApiErrors.of(HttpStatus.BAD_REQUEST, "currentPassword", exception.getMessage());
        }
        SessionUser.end(httpRequest);
        log.warn("Signed out user {} after {} wrong current passwords", userId, MAX_FAILED_PASSWORD_CHECKS);
        return ApiErrors.of(HttpStatus.UNAUTHORIZED, "form",
                "Too many incorrect attempts. Sign in again to continue.");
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
                "Your password could not be changed right now. Try again.");
    }
}
