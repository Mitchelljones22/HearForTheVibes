
package com.hereforthevibes.backend.ai;

import com.hereforthevibes.backend.auth.SessionUser;
import com.hereforthevibes.backend.subscription.Subscription;
import com.hereforthevibes.backend.subscription.SubscriptionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/ai")
public class AiChatController {

    private final AiService aiService;
    private final SubscriptionService subscriptionService;

    public AiChatController(
            AiService aiService,
            SubscriptionService subscriptionService) {
        this.aiService = aiService;
        this.subscriptionService = subscriptionService;
    }

    @PostMapping("/chat")
    public ResponseEntity<AiChatResponse> chat(
            @Valid @RequestBody AiChatRequest request,
            HttpServletRequest httpRequest) {

        Long userId = SessionUser.id(httpRequest);

        if (userId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        try {
            List<Subscription> subscriptions =
                    subscriptionService.list(userId);

            String subscriptionContext = subscriptions.stream()
                    .map(subscription ->
                            "Service: " + subscription.getServiceName()
                                    + ", Plan: " + subscription.getPlanTier()
                                    + ", Category: " + subscription.getCategory()
                                    + ", Cost: $" + subscription.getCost()
                                    + ", Billing: " + subscription.getBillingCycle()
                                    + ", Next renewal: " + subscription.getNextRenewalDate()
                                    + ", Status: " + subscription.getStatus()
                    )
                    .collect(Collectors.joining("\n"));

            String answer = aiService.ask(
                    request.question(),
                    subscriptionContext
            );

            return ResponseEntity.ok(
                    new AiChatResponse(answer, true)
            );

        } catch (AiService.AiServiceUnavailableException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new AiChatResponse(
                            "The AI assistant is temporarily unavailable. Please try again.",
                            true
                    ));
        }
    }
}