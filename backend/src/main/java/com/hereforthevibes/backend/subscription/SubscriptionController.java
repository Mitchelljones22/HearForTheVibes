package com.hereforthevibes.backend.subscription;

import com.hereforthevibes.backend.auth.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The logged-in user's subscriptions. Every endpoint needs a session (see SessionController)
 * and only ever touches that user's rows.
 *
 *   GET   /api/subscriptions        -> Subscription[] (soonest renewal first)
 *   POST  /api/subscriptions        body CreateSubscriptionRequest -> 201 Subscription, 409 already added
 *   PATCH /api/subscriptions/{id}   body { status } -> Subscription, 404 if it isn't this user's
 *
 * Errors use the same shape as registration: { errors: { field: message } }.
 */
@RestController
@RequestMapping("/api/subscriptions")
public class SubscriptionController {

    private final SubscriptionService subscriptionService;

    public SubscriptionController(SubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    @GetMapping
    public ResponseEntity<?> list(HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return unauthorized();
        List<SubscriptionResponse> subscriptions = subscriptionService.list(userId).stream()
                .map(SubscriptionResponse::from)
                .toList();
        return ResponseEntity.ok(subscriptions);
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody CreateSubscriptionRequest request, BindingResult bindingResult,
                                    HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return unauthorized();
        if (bindingResult.hasErrors()) return validationErrors(bindingResult);

        Subscription created = subscriptionService.create(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(SubscriptionResponse.from(created));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<?> updateStatus(@PathVariable Long id,
                                          @Valid @RequestBody UpdateSubscriptionStatusRequest request,
                                          BindingResult bindingResult, HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return unauthorized();
        if (bindingResult.hasErrors()) return validationErrors(bindingResult);

        // 404 for someone else's subscription too, so other users' IDs aren't revealed.
        return subscriptionService.updateStatus(userId, id, request.status())
                .<ResponseEntity<?>>map(s -> ResponseEntity.ok(SubscriptionResponse.from(s)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }

    private static ResponseEntity<?> validationErrors(BindingResult bindingResult) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (var error : bindingResult.getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(Map.of("errors", errors));
    }

    @ExceptionHandler(SubscriptionConflictException.class)
    public ResponseEntity<?> handleConflict(SubscriptionConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("errors",
                Map.of("form", exception.getMessage())));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<?> handleUnreadableRequest() {
        // Also covers dates that aren't YYYY-MM-DD and costs that aren't numbers.
        return ResponseEntity.badRequest().body(Map.of("errors",
                Map.of("form", "Check the details and try again.")));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> handleDatabaseFailure() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("errors",
                Map.of("form", "Subscriptions are temporarily unavailable. Try again.")));
    }
}
