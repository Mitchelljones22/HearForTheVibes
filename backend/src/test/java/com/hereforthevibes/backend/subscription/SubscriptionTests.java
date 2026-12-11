package com.hereforthevibes.backend.subscription;

import com.hereforthevibes.backend.plaid.PlaidItemRepository;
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
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The subscriptions API: logged-in users can list, add and change status of only their own subscriptions. */
@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
class SubscriptionTests {
    private static final String PASSWORD = "SubscriptionTest123!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired PlaidItemRepository plaidItems;
    @Autowired PasswordEncoder passwordEncoder;

    private MockHttpSession jane;
    private MockHttpSession bob;

    @BeforeEach
    void createUsers() throws Exception {
        // Children first: these tables point at users.
        subscriptions.deleteAll();
        plaidItems.deleteAll();
        users.deleteAll();
        users.save(new User("Jane", "Doe", "jane@example.com", passwordEncoder.encode(PASSWORD), "8165550123"));
        users.save(new User("Bob", "Roe", "bob@example.com", passwordEncoder.encode(PASSWORD), "8165550124"));
        jane = login("jane@example.com");
        bob = login("bob@example.com");
    }

    // --- Logged out ---

    @Test
    void listRequiresLogin() throws Exception {
        mvc.perform(get("/api/subscriptions")).andExpect(status().isUnauthorized());
    }

    @Test
    void addRequiresLogin() throws Exception {
        mvc.perform(post("/api/subscriptions").contentType(MediaType.APPLICATION_JSON).content(json(netflix())))
                .andExpect(status().isUnauthorized());
        assertThat(subscriptions.count()).isZero();
    }

    @Test
    void statusChangeRequiresLogin() throws Exception {
        long id = addAndGetId(jane, netflix());
        mvc.perform(patch("/api/subscriptions/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("status", "paused"))))
                .andExpect(status().isUnauthorized());
    }

    // --- Adding and listing ---

    @Test
    void newUserHasNoSubscriptions() throws Exception {
        mvc.perform(get("/api/subscriptions").session(jane))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void addReturnsTheSubscriptionInTheFrontendShape() throws Exception {
        Map<String, Object> body = netflix();
        body.put("serviceName", "  Netflix  ");

        add(jane, body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.serviceName").value("Netflix"))
                .andExpect(jsonPath("$.planTier").value("Standard"))
                .andExpect(jsonPath("$.category").value("entertainment"))
                .andExpect(jsonPath("$.cost").value(15.49))
                .andExpect(jsonPath("$.billingCycle").value("monthly"))
                .andExpect(jsonPath("$.nextRenewalDate").value("2026-12-20"))
                .andExpect(jsonPath("$.status").value("active"))
                .andExpect(jsonPath("$.plaidStreamId").isEmpty());
    }

    @Test
    void listShowsSoonestRenewalFirst() throws Exception {
        Map<String, Object> later = netflix();
        Map<String, Object> sooner = spotify();
        sooner.put("nextRenewalDate", "2026-12-01");
        add(jane, later).andExpect(status().isCreated());
        add(jane, sooner).andExpect(status().isCreated());

        mvc.perform(get("/api/subscriptions").session(jane))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].serviceName").value("Spotify"))
                .andExpect(jsonPath("$[1].serviceName").value("Netflix"));
    }

    @Test
    void planIsOptional() throws Exception {
        Map<String, Object> body = netflix();
        body.remove("planTier");
        add(jane, body).andExpect(status().isCreated()).andExpect(jsonPath("$.planTier").value(""));
    }

    @Test
    void missingFieldsGetAMessageEach() throws Exception {
        add(jane, new HashMap<>())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.serviceName").value("Service name is required."))
                .andExpect(jsonPath("$.errors.category").value("Pick a category."))
                .andExpect(jsonPath("$.errors.cost").value("Cost is required."))
                .andExpect(jsonPath("$.errors.billingCycle").value("Pick a billing cycle."))
                .andExpect(jsonPath("$.errors.nextRenewalDate").value("Next renewal date is required."));
        assertThat(subscriptions.count()).isZero();
    }

    @Test
    void invalidValuesAreRejected() throws Exception {
        Map<String, Object> body = netflix();
        body.put("category", "food");
        body.put("cost", 0);
        body.put("billingCycle", "weekly");
        add(jane, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.category").value("Pick a category."))
                .andExpect(jsonPath("$.errors.cost").value("Cost must be more than $0."))
                .andExpect(jsonPath("$.errors.billingCycle").value("Pick a billing cycle."));
    }

    @Test
    void moreThanTwoDecimalPlacesIsRejected() throws Exception {
        Map<String, Object> body = netflix();
        body.put("cost", 15.499);
        add(jane, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.cost").value("Cost can have at most 2 decimal places."));
    }

    @Test
    void dateMustBeYearMonthDay() throws Exception {
        Map<String, Object> body = netflix();
        body.put("nextRenewalDate", "12/20/2026");
        add(jane, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.form").value("Check the details and try again."));
    }

    // --- Bank charges ---

    @Test
    void sameBankChargeCannotBeAddedTwice() throws Exception {
        Map<String, Object> body = spotify();
        body.put("plaidStreamId", "stream-123");
        add(jane, body).andExpect(status().isCreated()).andExpect(jsonPath("$.plaidStreamId").value("stream-123"));
        add(jane, body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.form").value("You've already added this subscription."));
        assertThat(subscriptions.count()).isEqualTo(1);
    }

    @Test
    void differentUsersCanAddTheSameBankCharge() throws Exception {
        Map<String, Object> body = spotify();
        body.put("plaidStreamId", "stream-123");
        add(jane, body).andExpect(status().isCreated());
        add(bob, body).andExpect(status().isCreated());
    }

    @Test
    void manualEntriesCanRepeat() throws Exception {
        add(jane, netflix()).andExpect(status().isCreated());
        add(jane, netflix()).andExpect(status().isCreated());
        assertThat(subscriptions.count()).isEqualTo(2);
    }

    // --- Status changes ---

    @Test
    void statusChangeIsSaved() throws Exception {
        long id = addAndGetId(jane, netflix());
        setStatus(jane, id, "paused")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("paused"));

        mvc.perform(get("/api/subscriptions").session(jane))
                .andExpect(jsonPath("$[0].status").value("paused"));
    }

    @Test
    void unknownStatusIsRejected() throws Exception {
        long id = addAndGetId(jane, netflix());
        setStatus(jane, id, "deleted")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.status").value("Pick a status."));
    }

    @Test
    void unknownSubscriptionIsNotFound() throws Exception {
        setStatus(jane, 999_999, "paused").andExpect(status().isNotFound());
    }

    // --- Other users ---

    @Test
    void usersOnlySeeTheirOwnSubscriptions() throws Exception {
        add(jane, netflix()).andExpect(status().isCreated());
        mvc.perform(get("/api/subscriptions").session(bob))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void usersCannotChangeSomeoneElsesSubscription() throws Exception {
        long janesId = addAndGetId(jane, netflix());
        // Same answer as a subscription that doesn't exist, so IDs aren't revealed.
        setStatus(bob, janesId, "cancelled").andExpect(status().isNotFound());
        assertThat(subscriptions.findById(janesId).orElseThrow().getStatus()).isEqualTo(Subscription.Status.ACTIVE);
    }

    // --- Helpers ---

    private static Map<String, Object> netflix() {
        Map<String, Object> body = new HashMap<>();
        body.put("serviceName", "Netflix");
        body.put("planTier", "Standard");
        body.put("category", "entertainment");
        body.put("cost", 15.49);
        body.put("billingCycle", "monthly");
        body.put("nextRenewalDate", "2026-12-20");
        return body;
    }

    private static Map<String, Object> spotify() {
        Map<String, Object> body = new HashMap<>();
        body.put("serviceName", "Spotify");
        body.put("category", "entertainment");
        body.put("cost", 11.99);
        body.put("billingCycle", "monthly");
        body.put("nextRenewalDate", "2026-12-12");
        return body;
    }

    private ResultActions add(MockHttpSession session, Map<String, Object> body) throws Exception {
        return mvc.perform(post("/api/subscriptions").session(session)
                .contentType(MediaType.APPLICATION_JSON).content(json(body)));
    }

    private long addAndGetId(MockHttpSession session, Map<String, Object> body) throws Exception {
        String response = add(session, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(response).get("id").asLong();
    }

    private ResultActions setStatus(MockHttpSession session, long id, String status) throws Exception {
        return mvc.perform(patch("/api/subscriptions/" + id).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("status", status))));
    }

    private MockHttpSession login(String email) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private String json(Object body) throws Exception {
        return mapper.writeValueAsString(body);
    }
}
