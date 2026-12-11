package com.hereforthevibes.backend.emailchange;

import com.hereforthevibes.backend.common.SecureTokens;
import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Email change links that ProfileTests can't reach through the API: links that have expired,
 * two accounts at once (NFR-SEC-002), and the cleanup job. Links are stored directly here,
 * the way the service stores them, so no email has to be sent first.
 */
@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@AutoConfigureMockMvc
class EmailChangeTokenTests {
    private static final String PASSWORD = "OldPassword123!";
    private static final String JANE = "jane@example.com";
    private static final String BOB = "bob@example.com";
    private static final String NEW_EMAIL = "jane.new@example.com";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired EmailChangeTokenRepository tokens;
    @Autowired EmailChangeRateLimits rateLimits;
    @Autowired EmailChangeTokenCleanup cleanup;
    @Autowired PasswordEncoder passwordEncoder;
    @MockitoBean JavaMailSender mailSender;

    private User jane;
    private User bob;

    @BeforeEach
    void setUp() {
        rateLimits.clear();
        tokens.deleteAll();
        users.deleteAll();
        jane = users.save(new User("Jane", "Doe", JANE, passwordEncoder.encode(PASSWORD), "8165550123"));
        bob = users.save(new User("Bob", "Smith", BOB, passwordEncoder.encode(PASSWORD), "8165550199"));
    }

    @Test
    void anExpiredLinkIsRefusedAndTheEmailStays() throws Exception {
        String token = storeLink(jane, Instant.now().minus(Duration.ofMinutes(1)));

        confirm(token).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.token").isString());

        assertThat(users.findById(jane.getId()).orElseThrow().getEmail()).isEqualTo(JANE);
        // An expired request is no longer shown as pending either.
        mvc.perform(get("/api/profile").session(loggedIn(JANE)))
                .andExpect(jsonPath("$.pendingEmail").doesNotExist());
    }

    @Test
    void aLinkStillWorksUntilItExpires() throws Exception {
        String token = storeLink(jane, Instant.now().plus(Duration.ofMinutes(1)));

        confirm(token).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(NEW_EMAIL));
    }

    // NFR-SEC-002: one user's pending change is invisible to another, and a link only ever
    // changes the account that asked for it, whoever is signed in when it's opened.
    @Test
    void aPendingChangeBelongsOnlyToTheAccountThatAskedForIt() throws Exception {
        String token = storeLink(jane, Instant.now().plus(EmailChangeService.TOKEN_LIFETIME));
        MockHttpSession bobSession = loggedIn(BOB);

        mvc.perform(get("/api/profile").session(bobSession))
                .andExpect(jsonPath("$.email").value(BOB))
                .andExpect(jsonPath("$.pendingEmail").doesNotExist());
        mvc.perform(get("/api/profile").session(loggedIn(JANE)))
                .andExpect(jsonPath("$.pendingEmail").value(NEW_EMAIL));

        mvc.perform(post("/api/profile/email/confirm").session(bobSession)
                        .contentType(MediaType.APPLICATION_JSON).content(body(Map.of("token", token))))
                .andExpect(status().isOk());

        assertThat(users.findById(jane.getId()).orElseThrow().getEmail()).isEqualTo(NEW_EMAIL);
        assertThat(users.findById(bob.getId()).orElseThrow().getEmail()).isEqualTo(BOB);
    }

    @Test
    void cleanupDeletesOnlyLinksExpiredMoreThanADayAgo() {
        storeLink(jane, "two.days.ago@example.com", Instant.now().minus(Duration.ofDays(2)));
        storeLink(jane, "an.hour.ago@example.com", Instant.now().minus(Duration.ofHours(1)));
        storeLink(bob, "still.open@example.com", Instant.now().plus(Duration.ofMinutes(30)));

        cleanup.deleteExpiredTokens();

        assertThat(tokens.findAll()).extracting(EmailChangeToken::getNewEmail)
                .containsExactlyInAnyOrder("an.hour.ago@example.com", "still.open@example.com");
    }

    // ---- Helpers ----

    /** Stores a link the way EmailChangeService does (only the hash) and returns the raw token. */
    private String storeLink(User user, Instant expiresAt) {
        return storeLink(user, NEW_EMAIL, expiresAt);
    }

    private String storeLink(User user, String newEmail, Instant expiresAt) {
        String token = SecureTokens.generate();
        tokens.save(new EmailChangeToken(user, SecureTokens.hash(token), newEmail,
                expiresAt.minus(EmailChangeService.TOKEN_LIFETIME), expiresAt));
        return token;
    }

    private ResultActions confirm(String token) throws Exception {
        return mvc.perform(post("/api/profile/email/confirm").contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("token", token))));
    }

    private MockHttpSession loggedIn(String email) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private String body(Map<String, ?> fields) throws Exception {
        return mapper.writeValueAsString(fields);
    }
}
