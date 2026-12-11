package com.hereforthevibes.backend.password;

import com.hereforthevibes.backend.common.ApiErrors;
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

import java.util.Map;

/**
 * Forgotten-password flow, for users who aren't logged in.
 *
 *   POST /api/auth/forgot-password  body { email }
 *        200  always, for any well-formed email, so the response never reveals whether an
 *             account exists; a link is emailed only when one does
 *        400  { errors: { email } }   429 { errors: { form } }
 *
 *   POST /api/auth/reset-password   body { token, password }
 *        200  password changed, and every session for the account ended
 *        400  { errors: { token } } bad or used link, or { errors: { password } } weak or unchanged
 *        429  { errors: { form } }
 */
@RestController
public class PasswordResetController {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetController.class);

    private final ResetLinkSender resetLinkSender;
    private final PasswordResetService passwordResetService;
    private final AuthRateLimits rateLimits;

    public PasswordResetController(ResetLinkSender resetLinkSender, PasswordResetService passwordResetService,
                                   AuthRateLimits rateLimits) {
        this.resetLinkSender = resetLinkSender;
        this.passwordResetService = passwordResetService;
        this.rateLimits = rateLimits;
    }

    @PostMapping("/api/auth/forgot-password")
    public ResponseEntity<?> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request,
                                            BindingResult bindingResult, HttpServletRequest httpRequest) {
        if (bindingResult.hasErrors()) return ApiErrors.fromValidation(bindingResult);

        String ip = httpRequest.getRemoteAddr();
        if (!rateLimits.allowForgotPassword(ip, request.email())) {
            log.warn("Rate limited password reset requests from {}", ip);
            return ApiErrors.of(HttpStatus.TOO_MANY_REQUESTS, "form",
                    "Too many reset requests. Please wait a few minutes and try again.");
        }

        resetLinkSender.sendIfRegistered(request.email());
        return ResponseEntity.ok(Map.of("message",
                "If an account uses that email, a reset link is on its way."));
    }

    @PostMapping("/api/auth/reset-password")
    public ResponseEntity<?> resetPassword(@Valid @RequestBody ResetPasswordRequest request,
                                           BindingResult bindingResult, HttpServletRequest httpRequest) {
        String ip = httpRequest.getRemoteAddr();
        if (!rateLimits.allowResetPassword(ip)) {
            log.warn("Rate limited password reset attempts from {}", ip);
            return ApiErrors.of(HttpStatus.TOO_MANY_REQUESTS, "form",
                    "Too many attempts. Please wait a few minutes and try again.");
        }
        // A malformed token gets the same answer as an unknown one.
        if (bindingResult.hasFieldErrors("token")) throw new InvalidResetTokenException();
        if (bindingResult.hasErrors()) return ApiErrors.fromValidation(bindingResult);

        passwordResetService.resetPassword(request.token(), request.password());
        return ResponseEntity.ok(Map.of("message", "Your password has been reset."));
    }

    @ExceptionHandler(InvalidResetTokenException.class)
    public ResponseEntity<?> handleInvalidToken(InvalidResetTokenException exception) {
        return ApiErrors.of(HttpStatus.BAD_REQUEST, "token", exception.getMessage());
    }

    @ExceptionHandler(SamePasswordException.class)
    public ResponseEntity<?> handleSamePassword(SamePasswordException exception) {
        return ApiErrors.of(HttpStatus.BAD_REQUEST, "password", exception.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<?> handleUnreadableRequest() {
        // Do not return or log parser exceptions, which may contain submitted passwords or tokens.
        return ApiErrors.of(HttpStatus.BAD_REQUEST, "form", "Send a valid request.");
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> handleDatabaseFailure() {
        return ApiErrors.of(HttpStatus.SERVICE_UNAVAILABLE, "form",
                "Password reset is temporarily unavailable. Try again.");
    }
}
