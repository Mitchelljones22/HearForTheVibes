package com.hereforthevibes.backend.plaid;

import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import com.plaid.client.model.*;
import com.plaid.client.request.PlaidApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import retrofit2.Call;
import retrofit2.Response;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bank linking through Plaid, in three steps:
 * 1. createLinkToken  - a short-lived token the frontend uses to open the Plaid Link popup.
 * 2. linkBank         - swaps the public token Link returns for a permanent access token, stored server-side.
 * 3. detectSubscriptions - asks Plaid for the recurring charges it found in each linked bank.
 */
@Service
public class PlaidService {
    private static final Logger log = LoggerFactory.getLogger(PlaidService.class);
    private static final Pattern ERROR_CODE = Pattern.compile("\"error_code\"\\s*:\\s*\"([A-Z_]+)\"");
    // Plaid recommends at least 180 days of history for recurring-charge detection.
    private static final int DAYS_OF_HISTORY = 180;
    // Plaid categories for recurring charges that aren't subscriptions (see isNotASubscription).
    private static final Set<String> NOT_SUBSCRIPTIONS = Set.of(
            "LOAN_PAYMENTS", "TRANSFER_IN", "TRANSFER_OUT", "BANK_FEES", "INCOME");
    private static final Pattern PAYMENT_DESCRIPTION = Pattern.compile(
            "credit card.*payment|automatic payment|autopay|\\btransfer\\b", Pattern.CASE_INSENSITIVE);

    private final PlaidApi plaid;
    private final PlaidItemRepository plaidItemRepository;
    private final UserRepository userRepository;
    private final boolean configured;

    public PlaidService(PlaidApi plaid, PlaidItemRepository plaidItemRepository, UserRepository userRepository,
                        @Value("${plaid.client-id}") String clientId,
                        @Value("${plaid.secret}") String secret) {
        this.plaid = plaid;
        this.plaidItemRepository = plaidItemRepository;
        this.userRepository = userRepository;
        this.configured = !clientId.isBlank() && !secret.isBlank();
    }

    public String createLinkToken(Long userId) {
        requireConfigured();
        LinkTokenCreateRequest request = new LinkTokenCreateRequest()
                .user(new LinkTokenCreateRequestUser().clientUserId(userId.toString()))
                .clientName("Subscription Tracker")
                .products(List.of(Products.TRANSACTIONS))
                .transactions(new LinkTokenTransactions().daysRequested(DAYS_OF_HISTORY))
                .countryCodes(List.of(CountryCode.US))
                .language("en");
        return execute(plaid.linkTokenCreate(request), "start bank linking").getLinkToken();
    }

    @Transactional
    public PlaidItem linkBank(Long userId, String publicToken, String institutionName) {
        requireConfigured();
        ItemPublicTokenExchangeResponse exchanged = execute(
                plaid.itemPublicTokenExchange(new ItemPublicTokenExchangeRequest().publicToken(publicToken)),
                "finish linking your bank");

        User user = userRepository.getReferenceById(userId);
        PlaidItem saved = plaidItemRepository.save(
                new PlaidItem(user, exchanged.getItemId(), exchanged.getAccessToken(), institutionName));
        log.info("User {} linked bank {}", userId, saved.getId());
        return saved;
    }

    public List<PlaidItem> linkedBanks(Long userId) {
        return plaidItemRepository.findByUser_IdOrderByLinkedAtAsc(userId);
    }

    /**
     * Disconnects one of the user's banks. Returns false when the bank doesn't
     * exist or belongs to someone else. Plaid is told to revoke the access token
     * first; if that fails (e.g. the connection already expired), the local
     * record is still deleted so the user isn't stuck with it.
     */
    @Transactional
    public boolean removeBank(Long userId, Long bankId) {
        Optional<PlaidItem> item = plaidItemRepository.findByIdAndUser_Id(bankId, userId);
        if (item.isEmpty()) return false;

        revokeAccess(item.get());
        plaidItemRepository.delete(item.get());
        log.info("User {} removed bank {}", userId, bankId);
        return true;
    }

    /**
     * Disconnects every bank the user linked, for account deletion: each access token is revoked
     * at Plaid, then only this user's rows are deleted. Runs in the caller's transaction.
     */
    @Transactional
    public void removeAllBanks(Long userId) {
        Objects.requireNonNull(userId, "userId");
        List<PlaidItem> banks = linkedBanks(userId);
        banks.forEach(this::revokeAccess);
        plaidItemRepository.deleteByUser_Id(userId);
        if (!banks.isEmpty()) log.info("Removed {} linked banks for user {}", banks.size(), userId);
    }

    // Tells Plaid to revoke the access token. If that fails (e.g. the connection already
    // expired), the local record is still deleted so the user isn't stuck with it.
    private void revokeAccess(PlaidItem item) {
        if (!configured) return;
        try {
            execute(plaid.itemRemove(new ItemRemoveRequest().accessToken(item.getAccessToken())),
                    "disconnect the bank");
        } catch (PlaidApiException e) {
            log.warn("Removing bank {} locally even though Plaid's item/remove failed", item.getId());
        }
    }

    /** Recurring outflows across all of the user's linked banks, soonest predicted charge first. */
    public List<DetectedSubscription> detectSubscriptions(Long userId) {
        requireConfigured();
        long started = System.nanoTime();
        List<DetectedSubscription> detected = new ArrayList<>();
        List<PlaidItem> banks = linkedBanks(userId);

        for (PlaidItem item : banks) {
            TransactionsRecurringGetResponse recurring = execute(
                    plaid.transactionsRecurringGet(new TransactionsRecurringGetRequest().accessToken(item.getAccessToken())),
                    "load recurring charges");

            List<TransactionStream> outflows = recurring.getOutflowStreams();
            if (outflows == null) continue;

            for (TransactionStream stream : outflows) {
                // Skip streams Plaid has stopped seeing (cancelled or ended).
                if (!Boolean.TRUE.equals(stream.getIsActive())
                        || stream.getStatus() == TransactionStreamStatus.TOMBSTONED
                        || isNotASubscription(stream)) {
                    continue;
                }
                detected.add(toDetectedSubscription(stream, item.getInstitutionName()));
            }
        }

        detected.sort(Comparator.comparing(DetectedSubscription::predictedNextDate,
                Comparator.nullsLast(Comparator.naturalOrder())));
        log.info("Found {} recurring charges in {} linked banks for user {} ({} ms)",
                detected.size(), banks.size(), userId, (System.nanoTime() - started) / 1_000_000);
        return detected;
    }

    /**
     * Money moving between the user's own accounts or paying off debt repeats every
     * month too, but it isn't a subscription: credit card and loan payments,
     * transfers, and bank fees. Plaid's category catches most of these; the
     * description check covers streams Plaid didn't categorize.
     */
    private static boolean isNotASubscription(TransactionStream stream) {
        PersonalFinanceCategory category = stream.getPersonalFinanceCategory();
        // Set.of(...).contains(null) throws, so check for a missing category first.
        String primary = category == null ? null : category.getPrimary();
        if (primary != null && NOT_SUBSCRIPTIONS.contains(primary)) {
            return true;
        }
        String description = stream.getDescription();
        return description != null && PAYMENT_DESCRIPTION.matcher(description).find();
    }

    private static DetectedSubscription toDetectedSubscription(TransactionStream stream, String institutionName) {
        String merchant = stream.getMerchantName();
        String name = merchant != null && !merchant.isBlank() ? merchant : stream.getDescription();
        RecurringTransactionFrequency frequency = stream.getFrequency();

        return new DetectedSubscription(
                stream.getStreamId(),
                name,
                stream.getDescription(),
                amountOf(stream.getLastAmount()),
                amountOf(stream.getAverageAmount()),
                frequency == null ? null : frequency.getValue(),
                billingCycleOf(frequency),
                isoDate(stream.getLastDate()),
                isoDate(stream.getPredictedNextDate()),
                stream.getPersonalFinanceCategory() == null ? null : stream.getPersonalFinanceCategory().getPrimary(),
                institutionName
        );
    }

    /** Maps Plaid's frequency onto the app's billing cycles; anything else has no equivalent yet. */
    private static String billingCycleOf(RecurringTransactionFrequency frequency) {
        if (frequency == RecurringTransactionFrequency.MONTHLY) return "monthly";
        if (frequency == RecurringTransactionFrequency.ANNUALLY) return "yearly";
        return null;
    }

    private static double amountOf(TransactionStreamAmount amount) {
        // Outflow amounts are positive in Plaid; abs() guards against sign surprises.
        return amount == null || amount.getAmount() == null ? 0 : Math.abs(amount.getAmount());
    }

    private static String isoDate(LocalDate date) {
        return date == null ? null : date.toString();
    }

    private void requireConfigured() {
        if (!configured) {
            throw new PlaidApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Bank linking isn't set up on this server yet.");
        }
    }

    /** Runs a Plaid call and turns failures into messages that are safe to show the user. */
    private <T> T execute(Call<T> call, String action) {
        Response<T> response;
        try {
            response = call.execute();
        } catch (IOException e) {
            log.warn("Could not reach Plaid to {}: {}", action, e.getMessage());
            throw new PlaidApiException(HttpStatus.BAD_GATEWAY, "Couldn't reach the bank service. Try again.");
        }
        if (response.isSuccessful() && response.body() != null) {
            return response.body();
        }

        String errorCode = errorCodeOf(response);
        // Log only Plaid's error code, never tokens or the full body.
        log.warn("Plaid call to {} failed: HTTP {} {}", action, response.code(), errorCode);

        if ("PRODUCT_NOT_READY".equals(errorCode)) {
            throw new PlaidApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Your bank data is still loading. Try again in a minute.");
        }
        if ("ITEM_LOGIN_REQUIRED".equals(errorCode)) {
            throw new PlaidApiException(HttpStatus.CONFLICT,
                    "Your bank needs you to sign in again. Link it again to refresh the connection.");
        }
        throw new PlaidApiException(HttpStatus.BAD_GATEWAY, "Couldn't " + action + ". Try again.");
    }

    private static String errorCodeOf(Response<?> response) {
        try (var body = response.errorBody()) {
            if (body == null) return "UNKNOWN";
            Matcher matcher = ERROR_CODE.matcher(body.string());
            return matcher.find() ? matcher.group(1) : "UNKNOWN";
        } catch (IOException e) {
            return "UNKNOWN";
        }
    }
}
