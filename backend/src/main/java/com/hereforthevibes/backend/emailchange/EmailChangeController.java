package com.hereforthevibes.backend.emailchange;

import com.hereforthevibes.backend.common.ApiErrors;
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
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Confirms an email change from the link sent to the new address. Works without signing in,
 * since the link may be opened on another device: the 256-bit single-use token is the proof.
 * Requests to change the email go through PUT /api/profile.
 *
 *   POST /api/profile/email/confirm  body { token }
 *        200  { message, email }  the account now uses the new email
 *        400  { errors: { token } }  bad, expired, used or replaced link
 *        409  { errors: { email } }  another account started using that email meanwhile
 *        429  { errors: { form } }
 */
@RestController
public class EmailChangeController {
    private static final Logger log = LoggerFactory.getLogger(EmailChangeController.class);

    private final EmailChangeService emailChangeService;
    private final EmailChangeRateLimits rateLimits;

    public EmailChangeController(EmailChangeService emailChangeService, EmailChangeRateLimits rateLimits) {
        this.emailChangeService = emailChangeService;
        this.rateLimits = rateLimits;
    }

    @PostMapping("/api/profile/email/confirm")
    public ResponseEntity<?> confirm(@Valid @RequestBody ConfirmEmailChangeRequest request,
                                     BindingResult bindingResult, HttpServletRequest httpRequest) {
        String ip = httpRequest.getRemoteAddr();
        if (!rateLimits.allowConfirm(ip)) {
            log.warn("Rate limited email change confirmations from {}", ip);
            return ApiErrors.of(HttpStatus.TOO_MANY_REQUESTS, "form",
                    "Too many attempts. Please wait a few minutes and try again.");
        }
        // A malformed token gets the same answer as an unknown one.
        if (bindingResult.hasErrors()) throw new InvalidEmailChangeTokenException();

        String email = emailChangeService.confirm(request.token()).getEmail();
        return ResponseEntity.ok(Map.of("message", "Your email address was changed.", "email", email));
    }

    @ExceptionHandler(InvalidEmailChangeTokenException.class)
    public ResponseEntity<?> handleInvalidToken(InvalidEmailChangeTokenException exception) {
        return ApiErrors.of(HttpStatus.BAD_REQUEST, "token", exception.getMessage());
    }

    // DataIntegrityViolation: another account saved the same email between the check and the update.
    @ExceptionHandler({EmailTakenException.class, DataIntegrityViolationException.class})
    public ResponseEntity<?> handleEmailTaken() {
        return ApiErrors.of(HttpStatus.CONFLICT, "email",
                "Another account now uses that email, so it couldn't be changed.");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<?> handleUnreadableRequest() {
        return ApiErrors.of(HttpStatus.BAD_REQUEST, "form", "Send a valid request.");
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> handleDatabaseFailure() {
        return ApiErrors.of(HttpStatus.SERVICE_UNAVAILABLE, "form",
                "Your email couldn't be changed right now. Try again.");
    }
}
