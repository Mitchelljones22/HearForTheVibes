package com.hereforthevibes.backend.plaid;

import com.plaid.client.ApiClient;
import com.plaid.client.request.PlaidApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * Builds the Plaid API client from the PLAID_CLIENT_ID / PLAID_SECRET / PLAID_ENV
 * environment variables (see application.properties and docs/Plaid-Sandbox.md).
 * The keys are never committed; the app still starts without them, and the Plaid
 * endpoints answer "not set up" until they're provided.
 */
@Configuration
public class PlaidConfig {

    @Bean
    public PlaidApi plaidApi(@Value("${plaid.client-id}") String clientId,
                             @Value("${plaid.secret}") String secret,
                             @Value("${plaid.env}") String env) {
        Map<String, String> apiKeys = new HashMap<>();
        apiKeys.put("clientId", clientId);
        apiKeys.put("secret", secret);

        ApiClient apiClient = new ApiClient(apiKeys);
        // Sandbox unless someone explicitly asks for production.
        apiClient.setPlaidAdapter("production".equalsIgnoreCase(env) ? ApiClient.Production : ApiClient.Sandbox);
        return apiClient.createService(PlaidApi.class);
    }
}
