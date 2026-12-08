package com.hereforthevibes.backend.plaid;

import com.hereforthevibes.backend.subscription.SubscriptionRepository;
import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Bank linking endpoints, without calling Plaid: the Plaid keys are blanked below,
 * so these check login, ownership and the "not set up" path. Linked banks are
 * inserted straight into the database. (Properties set here beat environment
 * variables, so real keys in .env are ignored; application-test.properties can't do that.)
 */
@SpringBootTest(properties = {"plaid.client-id=", "plaid.secret="})
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
class PlaidTests {
    private static final String PASSWORD = "PlaidTest123!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired PlaidItemRepository plaidItems;
    @Autowired PasswordEncoder passwordEncoder;

    private User janeUser;
    private MockHttpSession jane;
    private MockHttpSession bob;

    @BeforeEach
    void createUsers() throws Exception {
        subscriptions.deleteAll();
        plaidItems.deleteAll();
        users.deleteAll();
        janeUser = users.save(new User("Jane", "Doe", "jane@example.com", passwordEncoder.encode(PASSWORD), "8165550123"));
        users.save(new User("Bob", "Roe", "bob@example.com", passwordEncoder.encode(PASSWORD), "8165550124"));
        jane = login("jane@example.com");
        bob = login("bob@example.com");
    }

    @Test
    void everyEndpointRequiresLogin() throws Exception {
        mvc.perform(post("/api/plaid/link-token")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/plaid/banks")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/plaid/detected-subscriptions")).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/plaid/banks/1")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/plaid/exchange").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("publicToken", "public-sandbox-x"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void withoutPlaidKeysLinkingSaysItIsNotSetUp() throws Exception {
        mvc.perform(post("/api/plaid/link-token").session(jane))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.errors.form").value("Bank linking isn't set up on this server yet."));
    }

    @Test
    void linkedBanksNeverIncludeTheAccessToken() throws Exception {
        plaidItems.save(new PlaidItem(janeUser, "item-1", "access-sandbox-secret-token", "First Platypus Bank"));

        String response = mvc.perform(get("/api/plaid/banks").session(jane))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].institutionName").value("First Platypus Bank"))
                .andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain("access-sandbox-secret-token", "item-1");
    }

    @Test
    void usersOnlySeeTheirOwnBanks() throws Exception {
        plaidItems.save(new PlaidItem(janeUser, "item-1", "access-sandbox-1", "First Platypus Bank"));
        mvc.perform(get("/api/plaid/banks").session(bob))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void usersCanRemoveTheirOwnBank() throws Exception {
        PlaidItem bank = plaidItems.save(new PlaidItem(janeUser, "item-1", "access-sandbox-1", "First Platypus Bank"));
        mvc.perform(delete("/api/plaid/banks/" + bank.getId()).session(jane)).andExpect(status().isNoContent());
        assertThat(plaidItems.count()).isZero();
    }

    @Test
    void usersCannotRemoveSomeoneElsesBank() throws Exception {
        PlaidItem bank = plaidItems.save(new PlaidItem(janeUser, "item-1", "access-sandbox-1", "First Platypus Bank"));
        mvc.perform(delete("/api/plaid/banks/" + bank.getId()).session(bob)).andExpect(status().isNotFound());
        assertThat(plaidItems.existsById(bank.getId())).isTrue();
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }
}
