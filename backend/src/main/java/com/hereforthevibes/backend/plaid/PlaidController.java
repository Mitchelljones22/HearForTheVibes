package com.hereforthevibes.backend.plaid;

import com.hereforthevibes.backend.auth.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Bank linking endpoints. All of them need a logged-in session (see SessionController).
 *
 *   POST /api/plaid/link-token              -> { linkToken }  opens Plaid Link in the browser
 *   POST /api/plaid/exchange                body { publicToken, institutionName } -> 201 LinkedBank
 *   GET  /api/plaid/banks                   -> LinkedBank[]
 *   DELETE /api/plaid/banks/{id}            -> 204, or 404 if it isn't this user's bank
 *   GET  /api/plaid/detected-subscriptions  -> DetectedSubscription[]
 */
@RestController
@RequestMapping("/api/plaid")
public class PlaidController {

    private final PlaidService plaidService;

    public PlaidController(PlaidService plaidService) {
        this.plaidService = plaidService;
    }

    @PostMapping("/link-token")
    public ResponseEntity<?> createLinkToken(HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return unauthorized();
        return ResponseEntity.ok(Map.of("linkToken", plaidService.createLinkToken(userId)));
    }

    @PostMapping("/exchange")
    public ResponseEntity<?> exchange(@Valid @RequestBody LinkBankRequest request, BindingResult bindingResult,
                                      HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return unauthorized();
        if (bindingResult.hasErrors()) {
            return ResponseEntity.badRequest().body(Map.of("errors",
                    Map.of("form", "Bank linking didn't finish. Try again.")));
        }
        PlaidItem item = plaidService.linkBank(userId, request.publicToken(), request.institutionName());
        return ResponseEntity.status(HttpStatus.CREATED).body(LinkedBankResponse.from(item));
    }

    @GetMapping("/banks")
    public ResponseEntity<?> linkedBanks(HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return unauthorized();
        List<LinkedBankResponse> banks = plaidService.linkedBanks(userId).stream()
                .map(LinkedBankResponse::from)
                .toList();
        return ResponseEntity.ok(banks);
    }

    @DeleteMapping("/banks/{id}")
    public ResponseEntity<?> removeBank(@PathVariable Long id, HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return unauthorized();
        // 404 for someone else's bank too, so IDs of other users' banks aren't revealed.
        return plaidService.removeBank(userId, id)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @GetMapping("/detected-subscriptions")
    public ResponseEntity<?> detectedSubscriptions(HttpServletRequest httpRequest) {
        Long userId = SessionUser.id(httpRequest);
        if (userId == null) return unauthorized();
        return ResponseEntity.ok(plaidService.detectSubscriptions(userId));
    }

    private static ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }

    @ExceptionHandler(PlaidApiException.class)
    public ResponseEntity<?> handlePlaidFailure(PlaidApiException exception) {
        return ResponseEntity.status(exception.getStatus()).body(Map.of("errors",
                Map.of("form", exception.getMessage())));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<?> handleUnreadableRequest() {
        return ResponseEntity.badRequest().body(Map.of("errors",
                Map.of("form", "Send a valid bank linking request.")));
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> handleDatabaseFailure() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("errors",
                Map.of("form", "Bank linking is temporarily unavailable. Try again.")));
    }
}
